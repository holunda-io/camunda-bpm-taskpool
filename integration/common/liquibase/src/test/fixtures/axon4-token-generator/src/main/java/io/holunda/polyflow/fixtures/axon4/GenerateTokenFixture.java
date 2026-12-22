package io.holunda.polyflow.fixtures.axon4;

import org.axonframework.eventhandling.GapAwareTrackingToken;
import org.axonframework.eventhandling.GlobalSequenceTrackingToken;
import org.axonframework.eventhandling.MultiSourceTrackingToken;
import org.axonframework.eventhandling.ReplayToken;
import org.axonframework.eventhandling.tokenstore.jpa.JpaTokenStore;
import org.axonframework.eventhandling.tokenstore.jpa.TokenEntry;
import org.axonframework.serialization.JavaSerializer;
import org.axonframework.serialization.Serializer;
import org.axonframework.serialization.json.JacksonSerializer;
import org.axonframework.serialization.xml.XStreamSerializer;
import org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy;
import org.hibernate.cfg.Configuration;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Generates synthetic rows through real Axon 4 APIs in an isolated JVM classpath. */
public final class GenerateTokenFixture {
    private GenerateTokenFixture() {
    }

    /** Writes a new local H2 database and portable SQL export; refuses existing databases. */
    public static void main(String[] args) throws Exception {
        Path directory = Path.of(System.getProperty("fixture.outputDirectory")).toAbsolutePath().normalize();
        Files.createDirectories(directory);
        Path database = directory.resolve("tokens");
        if (Files.exists(directory.resolve("tokens.mv.db"))) {
            throw new IllegalStateException("Fixture database already exists; run Maven clean before regenerating.");
        }
        String url = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        TokenEntry.clock = Clock.fixed(Instant.parse("2020-01-02T03:04:05Z"), ZoneOffset.UTC);
        Configuration configuration = new Configuration()
                .addAnnotatedClass(TokenEntry.class)
                .setPhysicalNamingStrategy(new CamelCaseToUnderscoresNamingStrategy())
                .setProperty("hibernate.connection.url", url)
                .setProperty("hibernate.connection.username", "sa")
                .setProperty("hibernate.connection.password", "")
                .setProperty("hibernate.hbm2ddl.auto", "create");
        try (var factory = configuration.buildSessionFactory(); var entityManager = factory.createEntityManager()) {
            entityManager.getTransaction().begin();
            try {
                for (var format : Map.<String, Serializer>of(
                        "json", JacksonSerializer.defaultSerializer(),
                        "xml", XStreamSerializer.defaultSerializer(),
                        "java", JavaSerializer.builder().build()).entrySet()) {
                    var store = JpaTokenStore.builder().entityManagerProvider(() -> entityManager)
                            .serializer(format.getValue()).nodeId("synthetic-fixture-writer").build();
                    String prefix = format.getKey();
                    store.initializeTokenSegments(prefix + "-global", 1, new GlobalSequenceTrackingToken(37));
                    store.initializeTokenSegments(prefix + "-uneven", 3, new GlobalSequenceTrackingToken(42));
                    store.initializeTokenSegments(prefix + "-gap", 4, GapAwareTrackingToken.newInstance(50, List.of(3L, 7L)));
                    store.initializeTokenSegments(prefix + "-replay", 1,
                            ReplayToken.createReplayToken(new GlobalSequenceTrackingToken(100),
                                    new GlobalSequenceTrackingToken(12), new LinkedHashMap<>(Map.of("reason", "synthetic-upgrade-test"))));
                    store.initializeTokenSegments(prefix + "-multi", 1,
                            new MultiSourceTrackingToken(new LinkedHashMap<>(Map.of("source-a", new GlobalSequenceTrackingToken(9)))));
                    store.initializeTokenSegments(prefix + "-empty", 1, null);
                    store.initializeTokenSegments(prefix + "-owned", 1, new GlobalSequenceTrackingToken(8));
                    store.fetchToken(prefix + "-owned", 0);
                }
                entityManager.getTransaction().commit();
            } finally {
                if (entityManager.getTransaction().isActive()) entityManager.getTransaction().rollback();
            }
        }
        Path sql = directory.resolve("tokens.sql");
        try (var connection = DriverManager.getConnection(url, "sa", ""); var statement = connection.createStatement()) {
            statement.execute("SCRIPT NOPASSWORDS NOSETTINGS TO '" + sql.toString().replace("'", "''") + "' TABLE TOKEN_ENTRY");
        }
        Files.writeString(sql, Files.readString(sql).lines().map(String::stripTrailing)
                .collect(Collectors.joining("\n", "", "\n")));
        Files.writeString(directory.resolve("README.txt"), """
                Synthetic fixture generated with Axon Framework 4.13.2, Hibernate 6.6.53.Final,
                Jackson 2.19.2, XStream 1.4.21 and H2 2.3.232. No production data.
                Rows were written through Axon 4 JpaTokenStore and its serializers.
                Includes JSON/XML/Java serialization, global/gap/replay/multi-source/null tokens,
                1/3/4 segment layouts, and deliberately owned rows. No MASK column.
                This is not a Mongo token collection or a historic domain-event fixture.
                """);
        System.out.println("Generated synthetic Axon 4 token fixture: " + sql);
    }
}
