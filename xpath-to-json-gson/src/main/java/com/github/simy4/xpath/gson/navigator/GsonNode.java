/*
 * Copyright 2026 Alex Simkin
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.github.simy4.xpath.gson.navigator;

import com.github.simy4.xpath.navigator.Node;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javax.xml.namespace.QName;

import java.util.Map;
import java.util.Objects;

/**
 * Location of a JSON value seen as an XML node.
 *
 * <ul>
 *   <li>root: the document node;
 *   <li>keyed: value of an object key, or an item of an array stored under an object key. Both are
 *       named after the key;
 *   <li>anonymous: item of an array that is not stored under a key (nested or root array).
 * </ul>
 *
 * <p>A node captures the value it was created for and an index hint. Array items are located by the
 * identity of that value first, so nodes stay valid when other items are inserted or removed.
 *
 * @author Alex Simkin
 * @since 3.0
 */
public final class GsonNode implements Node {

  /** Namespace of anonymous array items. JSON keys never have a namespace. */
  static final String ANONYMOUS_NAMESPACE = "urn:xpath-to-json:anonymous";

  static final QName ANONYMOUS = new QName(ANONYMOUS_NAMESPACE, "item");

  private enum Kind {
    ROOT,
    KEYED,
    ANONYMOUS
  }

  private final Kind kind;
  private final boolean attribute;
  private final String key;
  private GsonNode parent;
  private JsonElement value;
  private int hint;
  private boolean attached;
  private boolean removed;

  private GsonNode(
      Kind kind,
      GsonNode parent,
      String key,
      boolean attribute,
      int hint,
      JsonElement value,
      boolean attached) {
    this.kind = kind;
    this.parent = parent;
    this.key = key;
    this.attribute = attribute;
    this.hint = hint;
    this.value = value;
    this.attached = attached;
  }

  /**
   * Creates document node for given JSON value.
   *
   * @param root JSON document
   * @return document node
   */
  public static GsonNode root(JsonElement root) {
    return new GsonNode(Kind.ROOT, null, null, false, -1, root, true);
  }

  static GsonNode keyed(
      GsonNode parent, String key, int index, JsonElement value, boolean attribute) {
    return new GsonNode(Kind.KEYED, parent, key, attribute, index, value, true);
  }

  static GsonNode anonymous(GsonNode parent, int index, JsonElement value) {
    return new GsonNode(Kind.ANONYMOUS, parent, null, false, index, value, true);
  }

  static GsonNode detachedKeyed(GsonNode parent, String key, JsonElement value, boolean attribute) {
    return new GsonNode(Kind.KEYED, parent, key, attribute, -1, value, false);
  }

  static GsonNode detachedAnonymous(GsonNode parent, JsonElement value) {
    return new GsonNode(Kind.ANONYMOUS, parent, null, false, -1, value, false);
  }

  @Override
  public QName getName() {
    switch (kind) {
      case ROOT:
        return new QName(DOCUMENT);
      case KEYED:
        return new QName(key);
      default:
        return ANONYMOUS;
    }
  }

  @Override
  public String getText() {
    final StringBuilder text = new StringBuilder();
    appendText(get(), text);
    return text.toString();
  }

  /**
   * Current JSON value of this node.
   *
   * @return JSON value or {@code null} if the node no longer exists
   */
  public JsonElement get() {
    if (removed) {
      return null;
    }
    if (Kind.ROOT == kind || !attached) {
      return value;
    }
    final JsonElement parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (null == parentValue || !parentValue.isJsonObject()) {
        return null;
      }
      final JsonElement keyValue = parentValue.getAsJsonObject().get(key);
      if (null == keyValue || !keyValue.isJsonArray()) {
        return keyValue;
      }
      return itemOf(keyValue.getAsJsonArray());
    }
    return null == parentValue || !parentValue.isJsonArray()
        ? null
        : itemOf(parentValue.getAsJsonArray());
  }

  GsonNode getParent() {
    return parent;
  }

  String getKey() {
    return key;
  }

  boolean isRoot() {
    return Kind.ROOT == kind;
  }

  boolean isKeyed() {
    return Kind.KEYED == kind;
  }

  boolean isAnonymous() {
    return Kind.ANONYMOUS == kind;
  }

  boolean isAttribute() {
    return attribute;
  }

  boolean isAttached() {
    return attached;
  }

  /**
   * Marks this node as removed from the document. Its value may still be in an array as another
   * item that shares the same value instance, so a removed node must stop resolving by identity.
   * The hash code stays the same: the node may already be in a node set.
   */
  void markRemoved() {
    removed = true;
  }

  JsonElement value() {
    return value;
  }

  /**
   * Index of this node's value in given array.
   *
   * @param array array to search
   * @return index or {@code -1} if this node's value is not in the array
   */
  @SuppressWarnings("ReferenceEquality") // equal values may be different items: match identity
  int indexIn(JsonArray array) {
    if (0 <= hint && hint < array.size() && array.get(hint) == value) {
      return hint;
    }
    for (int i = 0; i < array.size(); i++) {
      if (array.get(i) == value) {
        hint = i;
        return i;
      }
    }
    return -1;
  }

  void attach(GsonNode parent, int index) {
    this.parent = parent;
    this.hint = index;
    this.attached = true;
  }

  void relocate(int index, JsonElement value) {
    this.hint = index;
    this.value = value;
  }

  void update(JsonElement value) {
    this.value = value;
  }

  private JsonElement itemOf(JsonArray array) {
    final int index = indexIn(array);
    return -1 == index ? null : array.get(index);
  }

  private int position() {
    if (removed) {
      return -1;
    }
    final JsonElement parentValue = parent.get();
    if (null == parentValue) {
      return -1;
    }
    if (Kind.KEYED == kind) {
      if (!parentValue.isJsonObject()) {
        return -1;
      }
      final JsonElement keyValue = parentValue.getAsJsonObject().get(key);
      return null != keyValue && keyValue.isJsonArray() ? indexIn(keyValue.getAsJsonArray()) : -1;
    }
    return parentValue.isJsonArray() ? indexIn(parentValue.getAsJsonArray()) : -1;
  }

  private static void appendText(JsonElement json, StringBuilder text) {
    if (null == json || json.isJsonNull()) {
      return;
    }
    if (json.isJsonPrimitive()) {
      text.append(json.getAsString());
    } else if (json.isJsonArray()) {
      for (JsonElement item : json.getAsJsonArray()) {
        appendText(item, text);
      }
    } else {
      for (Map.Entry<String, JsonElement> entry : ((JsonObject) json).entrySet()) {
        appendText(entry.getValue(), text);
      }
    }
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GsonNode)) {
      return false;
    }
    final GsonNode that = (GsonNode) o;
    return Kind.ROOT != kind
        && attached
        && that.attached
        && !removed
        && !that.removed
        && kind == that.kind
        && attribute == that.attribute
        && Objects.equals(key, that.key)
        && parent.equals(that.parent)
        && position() == that.position();
  }

  @Override
  public int hashCode() {
    if (Kind.ROOT == kind || !attached) {
      return System.identityHashCode(this);
    }
    return Objects.hash(kind, attribute, key, parent);
  }

  @Override
  public String toString() {
    final String name = Kind.KEYED == kind ? (attribute ? "@" : "") + key : kind.toString();
    return name + '=' + get();
  }
}
