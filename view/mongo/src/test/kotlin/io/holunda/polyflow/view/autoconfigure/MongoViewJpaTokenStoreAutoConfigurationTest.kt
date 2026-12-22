package io.holunda.polyflow.view.autoconfigure

import io.holunda.polyflow.view.mongo.TaskPoolMongoViewConfiguration
import io.holunda.polyflow.view.mongo.TaskPoolMongoViewConfiguration.Companion.TOKEN_STORE
import jakarta.persistence.EntityManagerFactory
import org.assertj.core.api.Assertions.assertThat
import org.axonframework.common.jpa.EntityManagerExecutor
import org.axonframework.conversion.GeneralConverter
import org.axonframework.messaging.core.configuration.MessagingConfigurer
import org.axonframework.messaging.core.unitofwork.ProcessingContext
import org.axonframework.messaging.core.unitofwork.transaction.jpa.JpaTransactionalExecutorProvider
import org.axonframework.messaging.eventhandling.processing.streaming.token.GlobalSequenceTrackingToken
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.JpaTokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.JpaTokenStoreConfiguration
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.AutoConfigurations
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration
import org.springframework.boot.test.context.FilteredClassLoader
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import org.springframework.orm.jpa.EntityManagerFactoryInfo
import org.springframework.context.annotation.Bean
import org.springframework.data.mongodb.core.convert.MappingMongoConverter
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.function.Supplier

internal class MongoViewJpaTokenStoreAutoConfigurationTest {
  private val runner = ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(MongoViewJpaTokenStoreAutoConfiguration::class.java))
    .withUserConfiguration(MongoMarker::class.java)

  @Test
  fun `custom named store works without JPA classes or a relational database`() {
    val tokens: TokenStore = mock()
    runner.withClassLoader(FilteredClassLoader("jakarta.persistence"))
      .withBean(TOKEN_STORE, TokenStore::class.java, Supplier { tokens })
      .run { context ->
        assertThat(context).hasNotFailed()
        assertThat(context.getBean(TOKEN_STORE)).isSameAs(tokens)
        assertThat(context).doesNotHaveBean("entityManagerFactory")
      }
  }

  @Test
  fun `named custom store suppresses JPA default even when JPA classes are present`() {
    val tokens: TokenStore = mock()
    runner.withBean(TOKEN_STORE, TokenStore::class.java, Supplier { tokens }).run { context ->
      assertThat(context).hasNotFailed()
      assertThat(context.getBean(TOKEN_STORE)).isSameAs(tokens)
      assertThat(context).doesNotHaveBean("entityManagerFactory")
    }
  }

  @Test
  fun `default requires real JPA infrastructure`() {
    runner.run { context ->
      assertThat(context).hasFailed()
      assertThat(context.startupFailure).hasStackTraceContaining("EntityManagerFactory")
    }
  }

  @Test
  fun `auto configuration is inactive without the Mongo view`() {
    ApplicationContextRunner()
      .withConfiguration(AutoConfigurations.of(MongoViewJpaTokenStoreAutoConfiguration::class.java))
      .run { context -> assertThat(context).doesNotHaveBean(TOKEN_STORE) }
  }

  @Test
  fun `default persists position for a new store instance and retains the native segment mask`() {
    val configuration = MessagingConfigurer.create().build()
    try {
      val converter = configuration.getComponent(GeneralConverter::class.java)
      runner.withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration::class.java, HibernateJpaAutoConfiguration::class.java, GenericTokenStoreAutoConfiguration::class.java))
        .withBean(GeneralConverter::class.java, Supplier { converter })
        .withPropertyValues("spring.datasource.url=jdbc:h2:mem:${UUID.randomUUID()}", "spring.jpa.hibernate.ddl-auto=create-drop")
        .run { context ->
          assertThat(context).hasNotFailed()
          val store = context.getBean(TOKEN_STORE, TokenStore::class.java)
          assertThat(store).isInstanceOf(JpaTokenStore::class.java)
          assertThat(context.getBean(TokenStore::class.java)).isSameAs(context.getBean("tokenStore"))
          val factory = context.getBean(EntityManagerFactory::class.java)
          inTransaction(factory) { processingContext ->
            val segments = store.initializeTokenSegments("mongo-projection", 2, GlobalSequenceTrackingToken(37), processingContext)
              .get(5, TimeUnit.SECONDS)
            assertThat(segments.map { it.mask }).containsExactly(1, 1)
          }
          val restored = JpaTokenStore(JpaTransactionalExecutorProvider(factory), converter, JpaTokenStoreConfiguration.DEFAULT)
          inTransaction(factory) { processingContext ->
            assertThat(restored.fetchToken("mongo-projection", 0, processingContext).get(5, TimeUnit.SECONDS))
              .isEqualTo(GlobalSequenceTrackingToken(37))
            restored.releaseClaim("mongo-projection", 0, processingContext).get(5, TimeUnit.SECONDS)
          }
        }
    } finally {
      configuration.shutdown()
    }
  }

  private fun inTransaction(factory: EntityManagerFactory, action: (ProcessingContext) -> Unit) {
    (factory as EntityManagerFactoryInfo).nativeEntityManagerFactory.createEntityManager().use { entityManager ->
      entityManager.transaction.begin()
      try {
        val processingContext: ProcessingContext = mock()
        whenever(processingContext.getResource(JpaTransactionalExecutorProvider.SUPPLIER_KEY))
          .thenReturn(Supplier { EntityManagerExecutor { entityManager } })
        action(processingContext)
        entityManager.transaction.commit()
      } finally {
        if (entityManager.transaction.isActive) entityManager.transaction.rollback()
      }
    }
  }

  /**
   * Models native auto-configuration of a default store for other processors.
   */
  @AutoConfiguration(after = [MongoViewJpaTokenStoreAutoConfiguration::class])
  class GenericTokenStoreAutoConfiguration {
    /**
     * Remains eligible despite the separately qualified Mongo store.
     */
    @Bean
    @ConditionalOnMissingBean(TokenStore::class)
    fun tokenStore(): TokenStore = mock()
  }

  /**
   * Supplies a Mongo view marker without starting repositories in these focused tests.
   */
  class MongoMarker {
    /**
     * Represents an application that enabled the Mongo view.
     */
    @Bean
    fun mongoView(): TaskPoolMongoViewConfiguration = mock()

    /**
     * Supplies the mapping dependency injected even on a mocked configuration instance.
     */
    @Bean
    fun mappingMongoConverter(): MappingMongoConverter = mock()
  }
}
