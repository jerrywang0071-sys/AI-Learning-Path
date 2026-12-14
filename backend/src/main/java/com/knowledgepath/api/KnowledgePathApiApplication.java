package com.knowledgepath.api;

import com.knowledgepath.api.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class KnowledgePathApiApplication {

  public static void main(String[] args) {
    SpringApplication.run(KnowledgePathApiApplication.class, args);
  }
}
