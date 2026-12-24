"""Verify LabDesk through HTTP against real MySQL and Redis."""
import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta
import json
import os
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4
from zoneinfo import ZoneInfo


class Client:
    def __init__(self, url, token=None):
        self.url = url.rstrip("/")
        self.token = token

    def request(self, path, data=None, key=None):
        headers = {"Content-Type": "application/json"}
        if self.token:
            headers["Authorization"] = "Bearer " + self.token
        if key:
            headers["Idempotency-Key"] = key
        request = Request(self.url + "/api" + path, headers=headers,
                          data=json.dumps(data).encode() if data is not None else None)
        try:
            with urlopen(request, timeout=20) as response:
                return response.status, json.load(response)
        except HTTPError as error:
            return error.code, json.load(error)

    def login(self, username, password=None):
        result = check(self.request("/login", {"username": username, "password": password or
                     os.getenv("LAB_DEMO_PASSWORD", "labdesk-demo")}), 200)
        return Client(self.url, result["token"])


def check(response, expected):
    actual, body = response
    assert actual == expected, f"expected {expected}, got {actual}: {body}"
    return body


def main(url):
    public = Client(url)
    check(public.request("/health"), 200)
    check(public.request("/devices"), 401)
    check(public.request("/login", {"username": "alice", "password": "invalid-fixture"}), 401)
    admin, alice, bob = (public.login(user) for user in ("admin", "alice", "bob"))
    before = check(admin.request("/devices"), 200)
    check(alice.request("/devices", {"name": "Forbidden"}), 403)
    check(admin.request("/devices", {"name": " "}), 400)
    check(admin.request("/devices/99999999/status", {"enabled": True}), 404)

    device = check(admin.request("/devices", {"name": "验收设备-" + uuid4().hex[:10]}), 200)
    device_id = device["id"]
    created = []
    try:
        assert device["enabled"] and all(row["id"] != device_id for row in before)
        assert device in check(alice.request("/devices"), 200)
        renamed = check(admin.request(f"/devices/{device_id}/update", {"name": "  " + device["name"] + "-改名  "}), 200)
        assert renamed["name"] == device["name"] + "-改名"
        assert renamed in check(alice.request("/devices"), 200)
        check(admin.request(f"/devices/{device_id}/status", {"enabled": None}), 400)
        check(bob.request(f"/devices/{device_id}/status", {"enabled": False}), 403)

        start = datetime.now(ZoneInfo("Asia/Shanghai")).replace(tzinfo=None, microsecond=0) + timedelta(days=2)
        end = start + timedelta(hours=1)
        slot = {"deviceId": device_id, "start": start.isoformat(), "end": end.isoformat()}
        check(alice.request("/bookings", slot), 400)
        check(alice.request("/bookings", {**slot, "start": start.isoformat() + ".001"}, uuid4().hex), 400)
        check(alice.request("/bookings", {**slot, "end": start.isoformat()}, uuid4().hex), 400)
        check(admin.request(f"/devices/{device_id}/status", {"enabled": False}), 200)
        assert not next(row for row in check(alice.request("/devices"), 200) if row["id"] == device_id)["enabled"]
        check(alice.request("/bookings", slot, uuid4().hex), 404)
        check(admin.request(f"/devices/{device_id}/status", {"enabled": True}), 200)
        print("PASS device CRUD scope, validation, cache invalidation and disabled reservation guard")

        with ThreadPoolExecutor(max_workers=20) as pool:
            competed = list(pool.map(lambda _: alice.request("/bookings", slot, uuid4().hex), range(20)))
        winners = [body for status, body in competed if status == 200]
        created.extend(winners)
        assert len(winners) == 1 and sum(status == 409 for status, _ in competed) == 19, competed
        winner = winners[0]
        assert winner["device_id"] == device_id and winner["start_at"] == start.isoformat()
        assert winner == check(alice.request("/bookings", slot, winner["request_key"]), 200)
        check(alice.request("/bookings", {**slot, "end": (end + timedelta(hours=1)).isoformat()},
                            winner["request_key"]), 409)
        assert winner in check(alice.request("/bookings"), 200)
        assert winner not in check(bob.request("/bookings"), 200)
        assert winner in check(admin.request("/bookings"), 200)
        adjacent = check(bob.request("/bookings", {**slot, "start": end.isoformat(),
                         "end": (end + timedelta(hours=1)).isoformat()}, uuid4().hex), 200)
        created.append(adjacent)
        check(bob.request(f"/bookings/{winner['id']}/cancel", {"version": 0}), 403)
        check(alice.request(f"/bookings/{winner['id']}/cancel", {"version": 1}), 409)
        check(alice.request(f"/bookings/{winner['id']}/cancel", {"version": 0}), 200)
        check(alice.request(f"/bookings/{winner['id']}/cancel", {"version": 0}), 409)
        created.append(check(bob.request("/bookings", slot, uuid4().hex), 200))
        print("PASS booking overlap: 20 requests → 1 success / 19 conflicts; replay, adjacency, cancellation and release")

        ticket = check(alice.request("/tickets", {"deviceId": device_id, "title": "验收报障", "description": "模拟试验故障"}), 200)
        path = f"/tickets/{ticket['id']}"
        assert ticket["status"] == "OPEN"
        assert ticket not in check(bob.request("/tickets"), 200)
        check(bob.request(path + "/events"), 403)
        check(alice.request(path + "/transition", {"status": "ACCEPTED", "version": 0}), 403)
        check(admin.request(path + "/transition", {"status": "CLOSED", "version": 0}), 409)
        with ThreadPoolExecutor(max_workers=20) as pool:
            raced = list(pool.map(lambda _: admin.request(path + "/transition",
                         {"status": "ACCEPTED", "version": 0}), range(20)))
        assert sum(status == 200 for status, _ in raced) == 1 and sum(status == 409 for status, _ in raced) == 19, raced
        assert len(check(alice.request(path + "/events"), 200)) == 2
        check(admin.request(path + "/transition", {"status": "PROCESSING", "version": 1, "note": "开始排查"}), 200)
        check(admin.request(path + "/transition", {"status": "RESOLVED", "version": 2}), 200)
        check(bob.request(path + "/transition", {"status": "CLOSED", "version": 3}), 403)
        check(alice.request(path + "/transition", {"status": "CLOSED", "version": 3}), 200)
        events = check(alice.request(path + "/events"), 200)
        assert [event["toStatus"] for event in events] == ["OPEN", "ACCEPTED", "PROCESSING", "RESOLVED", "CLOSED"]
        assert events[2]["note"] == "开始排查"
        print("PASS ticket transition: 20 requests → 1 success / 19 conflicts; five events and actor isolation")

        result = check(alice.request("/knowledge/ask", {"question": "如何取消预约？"}), 200)
        assert result["mode"] in {"RETRIEVAL_ONLY", "LLM", "FALLBACK"} and result["sources"]
        assert check(alice.request("/knowledge/ask", {"question": "xyz unrelated 12345"}), 200)["mode"] == "NO_EVIDENCE"
        configured = check(alice.request("/agent/status"), 200)["configured"]
        check(alice.request("/agent/chat", {"message": "test", "history": [{"role": "system", "content": "fixture"}]}), 400)
        if not configured:
            assert check(alice.request("/agent/chat", {"message": "查预约"}), 200)["mode"] == "NOT_CONFIGURED"
        check(alice.request("/logout", {}), 200)
        check(alice.request("/devices"), 401)
        print("PASS knowledge evidence, Agent configuration and history validation, logout invalidation")
    finally:
        for item in created:
            admin.request(f"/bookings/{item['id']}/cancel", {"version": item["version"]})
        admin.request(f"/devices/{device_id}/status", {"enabled": False})


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--url", default="http://127.0.0.1:18080")
    main(parser.parse_args().url)
