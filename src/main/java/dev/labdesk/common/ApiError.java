package dev.labdesk.common;

public final class ApiError extends RuntimeException {
    private final int status;

    private ApiError(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }
    public static ApiError badRequest(String message) { return new ApiError(400, message); }
    public static ApiError unauthorized() { return new ApiError(401, "需要登录或账号密码错误"); }
    public static ApiError forbidden() { return new ApiError(403, "没有操作权限"); }
    public static ApiError notFound(String message) { return new ApiError(404, message); }
    public static ApiError conflict(String message) { return new ApiError(409, message); }
}
