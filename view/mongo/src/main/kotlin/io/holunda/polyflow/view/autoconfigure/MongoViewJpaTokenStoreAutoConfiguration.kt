package io.holunda.polyflow.view.autoconfigure

import io.holunda.polyflow.view.mongo.TaskPoolMongoViewConfiguration
import io.holunda.polyflow.view.mongo.TaskPoolMongoViewConfiguration.Companion.TOKEN_STORE
import jakarta.persistence.EntityManagerFactory
import org.axonframework.conversion.GeneralConverter
import org.axonframework.messaging.core.unitofwork.transaction.jpa.JpaTransactionalExecutorProvider
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.TokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.JpaTokenStore
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.JpaTokenStoreConfiguration
import org.axonframework.messaging.eventhandling.processing.streaming.token.store.jpa.TokenEntry
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.domain.EntityScan
import org.springframework.context.annotation.Bean

/**
 * Supplies relational tokens for Mongo projections unless the application supplies the named store.
 * JPA infrastructure and the token schema must be supplied by the consuming application.
 */
@AutoConfiguration(beforeName = ["org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration"])
@ConditionalOnBean(TaskPoolMongoViewConfiguration::class)
@ConditionalOnClass(EntityManagerFactory::class)
@ConditionalOnMissingBean(name = [TOKEN_STORE])
@EntityScan(basePackageClasses = [TokenEntry::class])
class MongoViewJpaTokenStoreAutoConfiguration {
  /**
   * Creates the default durable store without changing any existing token positions.
   */
  @Bean(name = [TOKEN_STORE], defaultCandidate = false)
  fun mongoViewTokenStore(entityManagerFactory: EntityManagerFactory, converter: GeneralConverter): TokenStore =
    JpaTokenStore(JpaTransactionalExecutorProvider(entityManagerFactory), converter, JpaTokenStoreConfiguration.DEFAULT)
}
