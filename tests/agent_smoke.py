"""Exercise the native DashScope adapter with a local protocol fixture and real SQL tools."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import subprocess
from threading import Thread
import time
from uuid import uuid4
from zoneinfo import ZoneInfo

from smoke import Client, check

root = Path(__file__).resolve().parents[1]


def model_answer(message, reason):
    return {"request_id": "labdesk-fixture", "output": {"choices": [{"finish_reason": reason, "message": message}]},
            "usage": {"input_tokens": 100, "output_tokens": 10, "total_tokens": 110}}


class Fixture(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def read_body(self):
        if self.headers.get("Transfer-Encoding", "").lower() != "chunked":
            return self.rfile.read(int(self.headers["Content-Length"]))
        chunks = []
        while True:
            size = int(self.rfile.readline().split(b";", maxsplit=1)[0], 16)
            if not size:
                while self.rfile.readline() not in (b"\r\n", b""):
                    pass
                return b"".join(chunks)
            chunks.append(self.rfile.read(size))
            assert self.rfile.read(2) == b"\r\n"

    def do_POST(self):
        data = json.loads(self.read_body())
        if self.path == "/chat/completions":
            if "模拟故障" in data["messages"][-1]["content"]:
                self.respond(503, {"message": "fixture unavailable"})
            else:
                self.respond(200, {"choices": [{"message": {"content": "[1] 模拟知识回答"}}]})
            return
        if not self.path.endswith("/services/aigc/text-generation/generation"):
            self.respond(404, {"message": "unexpected protocol path"})
            return
        messages = data["input"]["messages"]
        tools = data["parameters"]["tools"]
        assert {tool["function"]["name"] for tool in tools} == {
            "list_my_bookings", "search_devices", "query_availability"}
        assert data["parameters"]["enable_thinking"] is False
        assert all("userId" not in tool["function"]["parameters"]["properties"] for tool in tools)
        if messages[-1]["role"] == "tool":
            counts = [row for row in messages if row["role"] == "tool"]
            assert counts[-1]["tool_call_id"] == "call-fixture"
            self.respond(200, model_answer({"role": "assistant", "content": "已查询，详情见工具结果。"}, "stop"))
            return
        name, arguments = messages[-1]["content"].split("\n", maxsplit=1)
        self.respond(200, model_answer({"role": "assistant", "content": "", "tool_calls": [
            {"id": "call-fixture", "type": "function", "function": {"name": name, "arguments": arguments}}
        ]}, "tool_calls"))

    def respond(self, status, data):
        body = json.dumps(data, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


def run(base):
    admin, alice, bob = (base.login(user) for user in ("admin", "alice", "bob"))
    assert check(alice.request("/agent/status"), 200) == {"configured": True}
    device = check(admin.request("/devices", {"name": "Agent验收-" + uuid4().hex[:10]}), 200)
    start = datetime.now(ZoneInfo("Asia/Shanghai")).replace(tzinfo=None, microsecond=0) + timedelta(days=3)
    end = start + timedelta(hours=1)
    booking = None

    def tool(client, name, arguments):
        result = check(client.request("/agent/chat", {"message": name + "\n" + json.dumps(arguments)}), 200)
        assert result["mode"] == "AGENT" and result["tools"][0]["name"] == name, result
        return result["tools"][0]

    try:
        time_args = {"start": start.isoformat(), "end": end.isoformat()}
        slot = {"deviceId": device["id"], **time_args}
        booking = check(alice.request("/bookings", slot, uuid4().hex), 200)
        found = tool(alice, "search_devices", {"name": device["name"]})
        assert found["result"] == [device]
        availability = tool(alice, "query_availability", slot)["result"]
        assert not availability["available"] and availability["free"] == [] and availability["occupied"] == [time_args]
        with ThreadPoolExecutor(max_workers=3) as pool:
            mine, other, privileged = pool.map(lambda c: tool(c, "list_my_bookings", time_args)["result"]["bookings"],
                                                (alice, bob, admin))
        assert booking["id"] in [row["id"] for row in mine]
        assert booking["id"] not in [row["id"] for row in other + privileged]
        assert not tool(alice, "list_my_bookings", {"userId": 1})["success"]
        assert not tool(alice, "write_booking", {})["success"]
        assert check(alice.request("/knowledge/ask", {"question": "预约的规则是什么？"}), 200)["mode"] == "LLM"
        failed = check(alice.request("/knowledge/ask", {"question": "预约规则，模拟故障"}), 200)
        assert failed["mode"] == "FALLBACK" and failed["sources"]
        print("PASS native DashScope HTTP fixture: three read-only tools, tool call ID, account isolation and rejected tool arguments")
        print("PASS knowledge model HTTP fixture: LLM and FALLBACK with sources")
    finally:
        if booking is not None:
            admin.request(f"/bookings/{booking['id']}/cancel", {"version": booking["version"]})
        admin.request(f"/devices/{device['id']}/status", {"enabled": False})


def main():
    with ThreadingHTTPServer(("127.0.0.1", 0), Fixture) as mocked:
        thread = Thread(target=mocked.serve_forever, daemon=True)
        thread.start()
        try:
            endpoint = "http://127.0.0.1:" + str(mocked.server_port)
            env = {**os.environ, "DASHSCOPE_API_KEY": "labdesk-local-fixture", "LAB_AGENT_BASE_URL": endpoint,
                   "LAB_AI_KEY": "labdesk-local-fixture", "LAB_AI_ENDPOINT": endpoint + "/chat/completions"}
            launcher = ["pwsh", "-NoProfile", "-File", str(root / "start.ps1"), "-Port", "18081"]
            subprocess.run(launcher, env=env, check=True, timeout=95)
            run(Client("http://127.0.0.1:18081"))
        finally:
            subprocess.run(["pwsh", "-NoProfile", "-File", str(root / "stop.ps1"), "-Port", "18081"], check=True)
            mocked.shutdown()
            thread.join()


if __name__ == "__main__":
    main()
