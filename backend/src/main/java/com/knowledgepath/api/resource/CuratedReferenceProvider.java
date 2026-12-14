package com.knowledgepath.api.resource;

import java.util.List;
import org.springframework.stereotype.Component;

/** Editorial links, not arbitrary provider URLs. They are neither fetched by the server nor marked live-verified. */
@Component
public class CuratedReferenceProvider implements ResourceProvider {
  @Override public String id() { return "curated-reference"; }
  @Override public int priority() { return 5; }
  @Override public boolean isEnabled() { return true; }

  @Override
  public List<ResourceCandidate> search(ResourceQuery query) {
    if (query.scope() == Scope.VIDEO || !ResourceSearchTerms.flyBuck(query.topic())) {
      return List.of();
    }
    return List.of(
        reference("article", "Fly-Buck 拓扑与基本电路构成 · 隔离式降压转换器设计",
            "从第 2 页图 2-1 了解初级与次级输出，再阅读第 3 节的工作原理。中文应用笔记 ZHCAD22。",
            "https://www.ti.com.cn/cn/lit/an/zhcad22/zhcad22.pdf#page=2"),
        reference("course", "Fly-Buck 拓扑入门 · What is a Flybuck?",
            "德州仪器的英文短课，介绍隔离式降压转换器的拓扑结构和适用场景。",
            "https://www.ti.com/en-us/design-development/educational-resources/video/5645576382001"));
  }

  private ResourceCandidate reference(String type, String title, String description, String url) {
    return new ResourceCandidate(null, type, title, description, url, "德州仪器 TI", "Fly-Buck",
        5, id(), "curated-reference", "精选官方资料，未实时检查可访问性。", false, false,
        ResourceCandidate.SUMMARY_NOT_APPLICABLE, null, null, null);
  }
}
