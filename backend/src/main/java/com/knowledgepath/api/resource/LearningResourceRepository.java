package com.knowledgepath.api.resource;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LearningResourceRepository extends JpaRepository<LearningResource, Long> {
  boolean existsByUrl(String url);

  /**
   * 返回同 URL 的第一条记录。历史数据可能存在重复 URL（早期导入未去重），
   * 因此这里不用单结果查询，避免 {@code NonUniqueResultException} 使搜索 500。
   */
  java.util.Optional<LearningResource> findFirstByUrl(String url);

  @Query("""
      select r from LearningResource r
      where lower(r.title) like lower(concat('%', :query, '%'))
         or lower(r.description) like lower(concat('%', :query, '%'))
         or ((lower(r.type) <> 'video' or lower(r.tags) not like '%,verified-video,%')
             and lower(r.tags) like lower(concat('%', :query, '%')))
      order by r.qualityScore desc, r.id desc
      """)
  List<LearningResource> search(@Param("query") String query);
}
