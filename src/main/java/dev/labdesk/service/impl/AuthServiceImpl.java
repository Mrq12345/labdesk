package dev.labdesk.service.impl;

import dev.labdesk.common.ApiError;
import dev.labdesk.dto.Requests.Login;
import dev.labdesk.entity.LabUser;
import dev.labdesk.mapper.SessionMapper;
import dev.labdesk.mapper.UserMapper;
import dev.labdesk.security.CurrentUser;
import dev.labdesk.service.AuthService;
import dev.labdesk.vo.Answers;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
class AuthServiceImpl implements AuthService {
    private final UserMapper users;
    private final SessionMapper sessions;
    private final BCryptPasswordEncoder passwords;
    private final String dummyHash;

    AuthServiceImpl(UserMapper users, SessionMapper sessions, BCryptPasswordEncoder passwords) {
        this.users = users;
        this.sessions = sessions;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    public Answers.Login login(Login input) {
        if (input.password().getBytes(StandardCharsets.UTF_8).length > 72) throw ApiError.unauthorized();
        LabUser user = users.findByUsername(input.username());
        boolean valid = passwords.matches(input.password(), user == null ? dummyHash : user.password());
        if (user == null || !valid) throw ApiError.unauthorized();
        String token = UUID.randomUUID().toString();
        sessions.save(token, user.id());
        return new Answers.Login(token, user.username(), user.role());
    }

    @Override
    public CurrentUser authenticate(String token) {
        if (token == null) throw ApiError.unauthorized();
        Long id = sessions.findUserId(token);
        LabUser user = id == null ? null : users.findById(id);
        if (user == null) throw ApiError.unauthorized();
        return new CurrentUser(user.id(), user.username(), user.role());
    }

    @Override
    public void logout(String token) {
        sessions.delete(token);
    }
}
