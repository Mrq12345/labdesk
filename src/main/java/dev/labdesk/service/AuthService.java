package dev.labdesk.service;

import dev.labdesk.dto.Requests.Login;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.vo.Answers;

public interface AuthService {
    Answers.Login login(Login input);
    CurrentUser authenticate(String token);
    void logout(String token);
}
