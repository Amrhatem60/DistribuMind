package com.distribumind.shared.integration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/** Starts a Testcontainer by default or uses a fresh database on the guarded B3 test cluster. */
public final class DisposablePostgres implements BeforeAllCallback, AfterAllCallback, ExecutionCondition {
    private static final String HOST = "127.0.0.1";
    private static final int PORT = 55474;
    private static final String CONTROL = "phase30b_b3_regression";
    private final String image;
    private final String nativeDirectory = System.getenv("B3_TEST_PGDATA");
    private PostgreSQLContainer<?> container;
    private String database;

    public DisposablePostgres(String image) { this.image=image; }

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        return nativeDirectory!=null || DockerClientFactory.instance().isDockerAvailable()
                ? ConditionEvaluationResult.enabled("Disposable PostgreSQL available")
                : ConditionEvaluationResult.disabled("Docker unavailable and isolated native test cluster not configured");
    }

    @Override
    public void beforeAll(ExtensionContext context) throws Exception {
        if (nativeDirectory==null) {
            container=new PostgreSQLContainer<>(image);
            container.start();
            return;
        }
        Path expected=Path.of(nativeDirectory).toRealPath();
        if (!expected.getFileName().toString().equals("pgdata")
                || !expected.getParent().getFileName().toString().startsWith("regression-")) {
            throw new IllegalStateException("Invalid disposable PostgreSQL directory");
        }
        database="b3_suite_"+UUID.randomUUID().toString().replace("-","");
        try (var connection=DriverManager.getConnection(nativeUrl(CONTROL),CONTROL,""); var statement=connection.createStatement()) {
            try (var identity=statement.executeQuery("SELECT current_database(), current_user, inet_server_port(), "
                    + "current_setting('data_directory'), current_setting('server_version_num')::int/10000")) {
                if (!identity.next() || !CONTROL.equals(identity.getString(1)) || !CONTROL.equals(identity.getString(2))
                        || identity.getInt(3)!=PORT || !expected.equals(Path.of(identity.getString(4)).toRealPath())
                        || identity.getInt(5)!=16) throw new IllegalStateException("Unexpected PostgreSQL test target");
            }
            statement.execute("CREATE DATABASE "+database);
        }
    }

    @Override
    public void afterAll(ExtensionContext context) {
        if (container!=null) container.stop();
    }

    public String getJdbcUrl() { return container!=null ? container.getJdbcUrl() : nativeUrl(getDatabaseName()); }
    public String getUsername() { return container!=null ? container.getUsername() : CONTROL; }
    public String getPassword() { return container!=null ? container.getPassword() : ""; }
    public String getDatabaseName() {
        if (container!=null) return container.getDatabaseName();
        if (database==null) throw new IllegalStateException("Disposable test database hasn't started");
        return database;
    }

    public void restore(Path archive) throws Exception {
        if (container!=null) {
            container.copyFileToContainer(MountableFile.forHostPath(archive), "/tmp/b3-test-snapshot.dump");
            var result=container.execInContainer("pg_restore","--exit-on-error","--single-transaction","--no-owner",
                    "--no-privileges","-U",getUsername(),"-d",getDatabaseName(),"/tmp/b3-test-snapshot.dump");
            if (result.getExitCode()!=0) throw new IllegalStateException("Isolated archive restore failed: "+result.getStderr());
            return;
        }
        Path restore=Path.of(System.getenv("B3_NATIVE_PG_CLIENT_BIN"),"pg_restore.exe").toRealPath();
        var command=new ProcessBuilder(restore.toString(),"--exit-on-error","--single-transaction","--no-owner",
                "--no-privileges","-h",HOST,"-p",String.valueOf(PORT),"-U",getUsername(),"-d",getDatabaseName(),archive.toString());
        command.environment().keySet().removeIf(name->name.startsWith("PG"));
        Path log=Files.createTempFile(Path.of(nativeDirectory).getParent(),"snapshot-restore-",".log");
        var process=command.redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(90,TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("Disposable restore timed out");
        }
        if (process.exitValue()!=0) throw new IllegalStateException("Disposable restore failed, see "+log);
    }

    private static String nativeUrl(String name) { return "jdbc:postgresql://"+HOST+":"+PORT+"/"+name; }
}
