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
package com.github.simy4.xpath.jackson.navigator;

import com.github.simy4.xpath.navigator.Node;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import javax.xml.namespace.QName;

import java.util.Objects;

/**
 * Location of a Jackson 3 JSON value seen as an XML node.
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
public final class Jackson3Node implements Node {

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
  private Jackson3Node parent;
  private JsonNode value;
  private int hint;
  private boolean attached;
  private boolean removed;

  private Jackson3Node(
      Kind kind,
      Jackson3Node parent,
      String key,
      boolean attribute,
      int hint,
      JsonNode value,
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
  public static Jackson3Node root(JsonNode root) {
    return new Jackson3Node(Kind.ROOT, null, null, false, -1, root, true);
  }

  static Jackson3Node keyed(
      Jackson3Node parent, String key, int index, JsonNode value, boolean attribute) {
    return new Jackson3Node(Kind.KEYED, parent, key, attribute, index, value, true);
  }

  static Jackson3Node anonymous(Jackson3Node parent, int index, JsonNode value) {
    return new Jackson3Node(Kind.ANONYMOUS, parent, null, false, index, value, true);
  }

  static Jackson3Node detachedKeyed(
      Jackson3Node parent, String key, JsonNode value, boolean attribute) {
    return new Jackson3Node(Kind.KEYED, parent, key, attribute, -1, value, false);
  }

  static Jackson3Node detachedAnonymous(Jackson3Node parent, JsonNode value) {
    return new Jackson3Node(Kind.ANONYMOUS, parent, null, false, -1, value, false);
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
  public JsonNode get() {
    if (removed) {
      return null;
    }
    if (Kind.ROOT == kind || !attached) {
      return value;
    }
    final JsonNode parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (null == parentValue || !parentValue.isObject()) {
        return null;
      }
      final JsonNode keyValue = parentValue.get(key);
      if (null == keyValue || !keyValue.isArray()) {
        return keyValue;
      }
      return itemOf((ArrayNode) keyValue);
    }
    return null == parentValue || !parentValue.isArray() ? null : itemOf((ArrayNode) parentValue);
  }

  Jackson3Node getParent() {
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

  JsonNode value() {
    return value;
  }

  /**
   * Index of this node's value in given array.
   *
   * @param array array to search
   * @return index or {@code -1} if this node's value is not in the array
   */
  @SuppressWarnings("ReferenceEquality") // equal values at other positions are other nodes
  int indexIn(ArrayNode array) {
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

  void attach(Jackson3Node parent, int index) {
    this.parent = parent;
    this.hint = index;
    this.attached = true;
  }

  void relocate(int index, JsonNode value) {
    this.hint = index;
    this.value = value;
  }

  void update(JsonNode value) {
    this.value = value;
  }

  private JsonNode itemOf(ArrayNode array) {
    final int index = indexIn(array);
    return -1 == index ? null : array.get(index);
  }

  private int position() {
    if (removed) {
      return -1;
    }
    final JsonNode parentValue = parent.get();
    if (null == parentValue) {
      return -1;
    }
    if (Kind.KEYED == kind) {
      if (!parentValue.isObject()) {
        return -1;
      }
      final JsonNode keyValue = parentValue.get(key);
      return null != keyValue && keyValue.isArray() ? indexIn((ArrayNode) keyValue) : -1;
    }
    return parentValue.isArray() ? indexIn((ArrayNode) parentValue) : -1;
  }

  private static void appendText(JsonNode json, StringBuilder text) {
    if (null == json || json.isNull() || json.isMissingNode()) {
      return;
    }
    if (json.isValueNode()) {
      text.append(json.asString());
    } else if (json.isArray()) {
      for (JsonNode item : json) {
        appendText(item, text);
      }
    } else {
      for (JsonNode item : (ObjectNode) json) {
        appendText(item, text);
      }
    }
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof Jackson3Node)) {
      return false;
    }
    final Jackson3Node that = (Jackson3Node) o;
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
