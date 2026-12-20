package com.distribumind.modules.auth.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.file.Path;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@Component
public class MockOtpMode implements ApplicationRunner {
    private final boolean requested;
    private final boolean persistentDemo;
    private final String profile;
    private final String address;
    private final String url;
    private final int serverPort;
    private final JdbcTemplate jdbc;
    private volatile PreviewPorts active;

    private record PreviewPorts(int database, int api, int ui) {}
    private static final PreviewPorts STANDARD = new PreviewPorts(55489, 18889, 15889);
    private static final PreviewPorts ALTERNATE = new PreviewPorts(55490, 18890, 15890);
    private static final PreviewPorts STAGE_ONE = new PreviewPorts(55506, 18906, 15906);
    private static final PreviewPorts NEXT_DEMO = new PreviewPorts(55507, 18907, 15907);
    private static final PreviewPorts PERSISTENT_DEMO = new PreviewPorts(55492, 18892, 15892);

    public MockOtpMode(@Value("${phase-e.mock-otp:false}") boolean requested,
                       @Value("${phase-e.persistent-demo-otp:false}") boolean persistentDemo,
                       @Value("${spring.profiles.active:}") String profile,
                       @Value("${server.address:}") String address,
                       @Value("${server.port:8080}") int serverPort,
                       @Value("${spring.datasource.url}") String url, JdbcTemplate jdbc) {
        this.requested = requested;
        this.persistentDemo = persistentDemo;
        this.profile = profile;
        this.address = address;
        this.serverPort = serverPort;
        this.url = url;
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments arguments) throws java.io.IOException {
        if (!requested) return;
        Path root = Path.of("").toAbsolutePath().normalize();
        var ports = serverPort == STAGE_ONE.api() ? STAGE_ONE
                : serverPort == NEXT_DEMO.api() ? NEXT_DEMO
                : serverPort == PERSISTENT_DEMO.api() ? PERSISTENT_DEMO
                : serverPort == ALTERNATE.api() ? ALTERNATE : STANDARD;
        boolean persistent = ports == PERSISTENT_DEMO || ports == NEXT_DEMO;
        String databaseName = persistent ? "academic_demo" : "academic_priority";
        Path isolatedDatabases = persistent
                ? root.toRealPath().resolve("artifacts/academic-demo/postgresql")
                : root.toRealPath().resolve("artifacts/academic-priority/databases");
        if (!profile.equals("phase-e-preview") || !address.equals("127.0.0.1")
                || serverPort != ports.api()
                || persistentDemo != persistent
                || !url.equals("jdbc:postgresql://127.0.0.1:" + ports.database() + "/" + databaseName)
                || !root.getFileName().toString().equals(ports == STAGE_ONE || ports == NEXT_DEMO ? "DistribuMind-Next" : "DistribuMind-Priority")) {
            throw new IllegalStateException("Mock OTP requires the isolated Phase E preview configuration");
        }
        var match = jdbc.queryForObject("""
                SELECT current_database() = ? AND inet_server_port() = ?
                       AND current_setting('server_version_num')::int BETWEEN 160000 AND 169999
                """, Boolean.class, databaseName, ports.database());
        Path data = Path.of(jdbc.queryForObject("SELECT current_setting('data_directory')", String.class)).toRealPath();
        if (!Boolean.TRUE.equals(match) || !data.startsWith(isolatedDatabases)
                || persistent && !data.equals(isolatedDatabases)
                || ports == STAGE_ONE && (!isolatedDatabases.equals(data.getParent())
                        || !data.getFileName().toString().matches("stage1-[a-f0-9]{10}"))
                || ports == ALTERNATE && (!isolatedDatabases.equals(data.getParent())
                        || !data.getFileName().toString().matches("bi-verify-[a-f0-9]{10}"))) {
            throw new IllegalStateException("Mock OTP requires a disposable priority database");
        }
        active = ports;
    }

    public boolean enabled() {
        return active != null;
    }

    public void requireLoopback(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        var ports = active;
        if (ports == null || !"127.0.0.1".equals(request.getServerName()) || request.getServerPort() != ports.api()
                || request.getHeader("Forwarded") != null || request.getHeader("X-Forwarded-For") != null
                || request.getHeader("X-Forwarded-Host") != null || request.getHeader("X-Forwarded-Proto") != null
                || origin != null && !("http://127.0.0.1:" + ports.ui()).equals(origin)
                || !java.util.Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1").contains(request.getRemoteAddr())) {
            throw new ResponseStatusException(NOT_FOUND);
        }
    }
}
