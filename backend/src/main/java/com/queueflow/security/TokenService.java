package com.queueflow.security;

import com.queueflow.config.AppProperties;
import com.queueflow.domain.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final long validityMinutes;

    public TokenService(JwtEncoder encoder, AppProperties props) {
        this.encoder = encoder;
        this.validityMinutes = props.security().tokenValidityMinutes();
    }

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer("queueflow")
                .issuedAt(now)
                .expiresAt(now.plus(validityMinutes, ChronoUnit.MINUTES))
                .subject(String.valueOf(user.getId()))
                .claim("name", user.getFullName())
                .claim("email", user.getEmail())
                .claim("roles", List.of(user.getRole().name()));
        if (user.getDepartment() != null) {
            claims.claim("departmentId", user.getDepartment().getId());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    public long validitySeconds() {
        return validityMinutes * 60;
    }
}
