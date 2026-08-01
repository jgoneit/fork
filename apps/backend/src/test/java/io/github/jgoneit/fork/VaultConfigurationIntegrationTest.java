package io.github.jgoneit.fork;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.vault.VaultContainer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class VaultConfigurationIntegrationTest {

    private static final String VAULT_ROOT_TOKEN = UUID.randomUUID().toString();

    @Container
    static final PostgreSQLContainer POSTGRESQL = new PostgreSQLContainer("postgres:18.4-alpine")
            .withDatabaseName("fork_vault_test")
            .withUsername("fork_vault_test")
            .withPassword(UUID.randomUUID().toString());

    @Container
    static final VaultContainer<?> VAULT = new VaultContainer<>("hashicorp/vault:2.0.3")
            .withVaultToken(VAULT_ROOT_TOKEN);

    @Test
    void loadsDatasourceCredentialsFromVaultUsingAppRole(@TempDir Path credentials)
            throws Exception {
        seedDatasourceSecret();
        configureAppRole();

        String roleId = vault(
                "vault",
                "read",
                "-field=role_id",
                "auth/approle/role/fork-backend/role-id"
        ).getStdout().trim();
        String secretId = vault(
                "vault",
                "write",
                "-field=secret_id",
                "-force",
                "auth/approle/role/fork-backend/secret-id"
        ).getStdout().trim();

        Files.writeString(
                credentials.resolve("spring.cloud.vault.app-role.role-id"),
                roleId,
                StandardCharsets.UTF_8
        );
        Files.writeString(
                credentials.resolve("spring.cloud.vault.app-role.secret-id"),
                secretId,
                StandardCharsets.UTF_8
        );

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(ForkApplication.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.profiles.active=vault",
                        "--VAULT_ADDR=" + VAULT.getHttpHostAddress(),
                        "--VAULT_CREDENTIALS_DIR=" + credentials.toAbsolutePath() + "/"
                )) {
            Environment environment = context.getEnvironment();
            assertThat(environment.getProperty("spring.datasource.url"))
                    .isEqualTo(POSTGRESQL.getJdbcUrl());
            assertThat(environment.getProperty("spring.datasource.username"))
                    .isEqualTo(POSTGRESQL.getUsername());
            assertThat(environment.getProperty("spring.datasource.password")).isNotBlank();

            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("select current_database()", String.class))
                    .isEqualTo(POSTGRESQL.getDatabaseName());
            assertThat(jdbc.queryForObject("select current_user", String.class))
                    .isEqualTo(POSTGRESQL.getUsername());
        }
    }

    private static void seedDatasourceSecret() throws IOException, InterruptedException {
        vault(
                "vault",
                "kv",
                "put",
                "secret/fork",
                "spring.datasource.url=" + POSTGRESQL.getJdbcUrl(),
                "spring.datasource.username=" + POSTGRESQL.getUsername(),
                "spring.datasource.password=" + POSTGRESQL.getPassword()
        );
    }

    private static void configureAppRole() throws IOException, InterruptedException {
        vault("vault", "auth", "enable", "approle");
        vault(
                "/bin/sh",
                "-c",
                "printf '%s\\n' 'path \"secret/data/fork\" {'"
                        + " '  capabilities = [\"read\"]' '}'"
                        + " > /tmp/fork-backend-policy.hcl"
                        + " && vault policy write fork-backend /tmp/fork-backend-policy.hcl"
        );
        vault(
                "vault",
                "write",
                "auth/approle/role/fork-backend",
                "token_policies=fork-backend",
                "token_ttl=0",
                "token_max_ttl=0",
                "token_explicit_max_ttl=24h",
                "token_period=1h",
                "secret_id_ttl=192h",
                "secret_id_num_uses=16"
        );

        assertThat(vault(
                "vault",
                "read",
                "-field=token_explicit_max_ttl",
                "auth/approle/role/fork-backend"
        ).getStdout().trim()).isEqualTo("86400");
    }

    private static ExecResult vault(String... command) throws IOException, InterruptedException {
        ExecResult result = VAULT.execInContainer(command);
        assertThat(result.getExitCode())
                .as("Vault command failed: %s", result.getStderr())
                .isZero();
        return result;
    }
}
