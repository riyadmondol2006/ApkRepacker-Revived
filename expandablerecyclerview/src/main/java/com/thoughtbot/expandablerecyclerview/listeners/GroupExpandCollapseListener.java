/*
 * Apk Repacker Revived third-party notice:
 * Based on expandable-recycler-view (thoughtbot), https://github.com/thoughtbot/expandable-recycler-view
 * Copyright notices of that project:
 *   Copyright (c) 2016 Amanda Hill and thoughtbot, inc.
 * Licensed under the MIT License. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Any changes made for ApkRepacker and Apk Repacker Revived are recorded in the git history.
 */
package com.thoughtbot.expandablerecyclerview.listeners;

import com.thoughtbot.expandablerecyclerview.models.ExpandableGroup;

public interface GroupExpandCollapseListener {

  /**
   * Called when a group is expanded
   * @param group the {@link ExpandableGroup} being expanded
   */
  void onGroupExpanded(ExpandableGroup group);

  /**
   * Called when a group is collapsed
   * @param group the {@link ExpandableGroup} being collapsed
   */
  void onGroupCollapsed(ExpandableGroup group);
}
