package com.knowledgepath.api.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.Cache;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {
  @Bean
  @Override
  public CacheErrorHandler errorHandler() {
    return new CacheErrorHandler() {
      @Override
      public void handleCacheGetError(RuntimeException exception, Cache cache, Object key) {
      }

      @Override
      public void handleCachePutError(RuntimeException exception, Cache cache, Object key, Object value) {
      }

      @Override
      public void handleCacheEvictError(RuntimeException exception, Cache cache, Object key) {
      }

      @Override
      public void handleCacheClearError(RuntimeException exception, Cache cache) {
      }
    };
  }
}
