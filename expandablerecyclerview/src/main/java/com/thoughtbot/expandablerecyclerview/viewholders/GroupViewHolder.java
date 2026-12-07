/*
 * Apk Repacker Revived third-party notice:
 * Based on expandable-recycler-view (thoughtbot), https://github.com/thoughtbot/expandable-recycler-view
 * Copyright notices of that project:
 *   Copyright (c) 2016 Amanda Hill and thoughtbot, inc.
 * Licensed under the MIT License. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Any changes made for ApkRepacker and Apk Repacker Revived are recorded in the git history.
 */
package com.thoughtbot.expandablerecyclerview.viewholders;

import androidx.recyclerview.widget.RecyclerView;
import android.view.View;
import android.view.View.OnClickListener;
import com.thoughtbot.expandablerecyclerview.listeners.OnGroupClickListener;
import com.thoughtbot.expandablerecyclerview.models.ExpandableGroup;

/**
 * ViewHolder for the {@link ExpandableGroup#title} in a {@link ExpandableGroup}
 *
 * The current implementation does now allow for sub {@link View} of the parent view to trigger
 * a collapse / expand. *Only* click events on the parent {@link View} will trigger a collapse or
 * expand
 */
public abstract class GroupViewHolder extends RecyclerView.ViewHolder implements OnClickListener {

  private OnGroupClickListener listener;

  public GroupViewHolder(View itemView) {
    super(itemView);
    itemView.setOnClickListener(this);
  }

  @Override
  public void onClick(View v) {
    if (listener != null) {
      listener.onGroupClick(getAdapterPosition());
    }
  }

  public void setOnGroupClickListener(OnGroupClickListener listener) {
    this.listener = listener;
  }

  public void expand() {}

  public void collapse() {}
}
