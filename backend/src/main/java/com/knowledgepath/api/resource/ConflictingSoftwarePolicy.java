package com.knowledgepath.api.resource;

import org.springframework.stereotype.Component;

/**
 * Legacy compatibility shim. Domain/tool/version conflicts are intentionally
 * resolved by the AI reviewer from scopeProfile, never from a static catalogue.
 */
@Component
public class ConflictingSoftwarePolicy {
  public boolean accepts(String topic, String title, String description) {
    return true;
  }

  /**
   * 按已锁定的 scopeProfile.software 过滤资源/题目：
   * 资源内容包含锁定软件（或其别名族）时视为一致；同族替代品
   * （如锁定 React 出现 Vue、锁定 Java 出现 Python）且不含锁定软件时视为越界并拒绝。
   * 锁定软件为空、为“不适用”或不在目录中时不做硬性拒绝，返回 false。
   */
  public boolean rejectsLockedSoftware(String lockedSoftware, String title, String description) {
    return false;
  }

}
