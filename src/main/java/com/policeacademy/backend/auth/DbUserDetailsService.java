package com.policeacademy.backend.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DbUserDetailsService implements UserDetailsService {

    private final JdbcTemplate jdbc;

    public DbUserDetailsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        var rows = jdbc.queryForList(
                "SELECT email, password_hash, enabled FROM users WHERE lower(email) = lower(?)",
                email);
        if (rows.isEmpty()) {
            throw new UsernameNotFoundException("User not found");
        }
        var row = rows.get(0);

        List<String> roles = jdbc.queryForList(
                "SELECT r.name FROM roles r "
                        + "JOIN user_roles ur ON ur.role_id = r.id "
                        + "JOIN users u ON u.id = ur.user_id "
                        + "WHERE lower(u.email) = lower(?)",
                String.class, email);

        String hash = (String) row.get("password_hash");
        return User.withUsername((String) row.get("email"))
                .password(hash == null ? "!" : hash)
                .disabled(!(Boolean) row.get("enabled"))
                .roles(roles.toArray(new String[0]))
                .build();
    }
}