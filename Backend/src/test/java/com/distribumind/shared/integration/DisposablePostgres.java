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
    private final String image;
    private final boolean priority = System.getenv("E_TEST_PGDATA") != null;
    private final String nativeDirectory = System.getenv(priority ? "E_TEST_PGDATA" : "B3_TEST_PGDATA");
    private final int port = priority ? priorityPort() : 55474;
    private final String control = priority ? "academic_priority" : "phase30b_b3_regression";
    private final String password = priority ? System.getenv("E_TEST_DB_PASSWORD") : "";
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
        if (priority ? !priorityPath(expected) || password == null || password.isBlank()
                : !expected.getFileName().toString().equals("pgdata")
                || !expected.getParent().getFileName().toString().startsWith("regression-")) {
            throw new IllegalStateException("Invalid disposable PostgreSQL directory");
        }
        database=(priority ? "e_suite_" : "b3_suite_")+UUID.randomUUID().toString().replace("-","");
        try (var connection=DriverManager.getConnection(nativeUrl(control),control,password); var statement=connection.createStatement()) {
            try (var identity=statement.executeQuery("SELECT current_database(), current_user, inet_server_port(), "
                    + "current_setting('data_directory'), current_setting('server_version_num')::int/10000")) {
                if (!identity.next() || !control.equals(identity.getString(1)) || !control.equals(identity.getString(2))
                        || identity.getInt(3)!=port || !expected.equals(Path.of(identity.getString(4)).toRealPath())
                        || identity.getInt(5)!=16) throw new IllegalStateException("Unexpected PostgreSQL test target");
            }
            statement.execute("CREATE DATABASE "+database);
        }
    }

    private static boolean priorityPath(Path path) {
        String cluster = path.getFileName().toString();
        if (path.endsWith(Path.of("DistribuMind-Next", "artifacts", "academic-priority", "databases", cluster))) {
            return cluster.matches("stage1-[a-f0-9]{10}") && "55506".equals(System.getenv("E_TEST_DB_PORT"));
        }
        return path.endsWith(Path.of("DistribuMind-Priority", "artifacts", "academic-priority",
                "databases", cluster)) && (cluster.startsWith("phase-e-verify-") || cluster.startsWith("invoice-verify-")
                || cluster.startsWith("bi-verify-")
                || cluster.matches("assistant-v2-[a-f0-9]{10}") && "55495".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("what-if-v2-[a-f0-9]{10}") && "55496".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("dashboard-v2-[a-f0-9]{10}") && "55497".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("decision-v2-[a-f0-9]{10}") && "55498".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("apv1-[a-f0-9]{10}") && "55500".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("rpv2-[a-f0-9]{10}") && "55501".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("ruv3-[a-f0-9]{10}") && "55502".equals(System.getenv("E_TEST_DB_PORT"))
                || cluster.matches("priority-release-[a-f0-9]{10}") && "55505".equals(System.getenv("E_TEST_DB_PORT")));
    }

    private static int priorityPort() {
        String configured = System.getenv("E_TEST_DB_PORT");
        if (configured == null || configured.equals("55489")) return 55489;
        if (configured.equals("55490")) return 55490;
        if (configured.equals("55495")) return 55495;
        if (configured.equals("55496")) return 55496;
        if (configured.equals("55497")) return 55497;
        if (configured.equals("55498")) return 55498;
        if (configured.equals("55500")) return 55500;
        if (configured.equals("55501")) return 55501;
        if (configured.equals("55502")) return 55502;
        if (configured.equals("55505")) return 55505;
        if (configured.equals("55506")) return 55506;
        throw new IllegalStateException("Invalid priority PostgreSQL test port");
    }

    @Override
    public void afterAll(ExtensionContext context) {
        if (container!=null) container.stop();
    }

    public String getJdbcUrl() { return container!=null ? container.getJdbcUrl() : nativeUrl(getDatabaseName()); }
    public String getUsername() { return container!=null ? container.getUsername() : control; }
    public String getPassword() { return container!=null ? container.getPassword() : password; }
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
        Path restore=Path.of(System.getenv(priority ? "E_TEST_PG_CLIENT_BIN" : "B3_NATIVE_PG_CLIENT_BIN"),"pg_restore.exe").toRealPath();
        var command=new ProcessBuilder(restore.toString(),"--exit-on-error","--single-transaction","--no-owner",
                "--no-privileges","-h",HOST,"-p",String.valueOf(port),"-U",getUsername(),"-d",getDatabaseName(),archive.toString());
        command.environment().keySet().removeIf(name->name.startsWith("PG"));
        if (priority) command.environment().put("PGPASSWORD", password);
        Path log=Files.createTempFile(Path.of(nativeDirectory).getParent(),"snapshot-restore-",".log");
        var process=command.redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!process.waitFor(90,TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IllegalStateException("Disposable restore timed out");
        }
        if (process.exitValue()!=0) throw new IllegalStateException("Disposable restore failed, see "+log);
    }

    private String nativeUrl(String name) { return "jdbc:postgresql://"+HOST+":"+port+"/"+name; }
}
