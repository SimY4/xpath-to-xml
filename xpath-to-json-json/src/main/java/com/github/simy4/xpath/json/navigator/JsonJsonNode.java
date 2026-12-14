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
package com.github.simy4.xpath.json.navigator;

import com.github.simy4.xpath.navigator.Node;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.xml.namespace.QName;

import java.util.Objects;

/**
 * Location of an org.json value seen as an XML node.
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
 * Values are plain Java objects: {@link JSONObject}, {@link JSONArray}, strings, numbers, booleans
 * and {@link JSONObject#NULL}.
 *
 * @author Alex Simkin
 * @since 3.0
 */
public final class JsonJsonNode implements Node {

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
  private JsonJsonNode parent;
  private Object value;
  private int hint;
  private boolean attached;
  private boolean removed;

  private JsonJsonNode(
      Kind kind,
      JsonJsonNode parent,
      String key,
      boolean attribute,
      int hint,
      Object value,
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
  public static JsonJsonNode root(Object root) {
    return new JsonJsonNode(Kind.ROOT, null, null, false, -1, root, true);
  }

  static JsonJsonNode keyed(
      JsonJsonNode parent, String key, int index, Object value, boolean attribute) {
    return new JsonJsonNode(Kind.KEYED, parent, key, attribute, index, value, true);
  }

  static JsonJsonNode anonymous(JsonJsonNode parent, int index, Object value) {
    return new JsonJsonNode(Kind.ANONYMOUS, parent, null, false, index, value, true);
  }

  static JsonJsonNode detachedKeyed(
      JsonJsonNode parent, String key, Object value, boolean attribute) {
    return new JsonJsonNode(Kind.KEYED, parent, key, attribute, -1, value, false);
  }

  static JsonJsonNode detachedAnonymous(JsonJsonNode parent, Object value) {
    return new JsonJsonNode(Kind.ANONYMOUS, parent, null, false, -1, value, false);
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
  public Object get() {
    if (removed) {
      return null;
    }
    if (Kind.ROOT == kind || !attached) {
      return value;
    }
    final Object parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (!(parentValue instanceof JSONObject)) {
        return null;
      }
      final Object keyValue = ((JSONObject) parentValue).opt(key);
      return keyValue instanceof JSONArray ? itemOf((JSONArray) keyValue) : keyValue;
    }
    return parentValue instanceof JSONArray ? itemOf((JSONArray) parentValue) : null;
  }

  JsonJsonNode getParent() {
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

  Object value() {
    return value;
  }

  /**
   * Index of this node's value in given array.
   *
   * @param array array to search
   * @return index or {@code -1} if this node's value is not in the array
   */
  @SuppressWarnings("ReferenceEquality") // equal values at other positions are other nodes
  int indexIn(JSONArray array) {
    if (0 <= hint && hint < array.length() && array.opt(hint) == value) {
      return hint;
    }
    for (int i = 0; i < array.length(); i++) {
      if (array.opt(i) == value) {
        hint = i;
        return i;
      }
    }
    return -1;
  }

  void attach(JsonJsonNode parent, int index) {
    this.parent = parent;
    this.hint = index;
    this.attached = true;
  }

  void relocate(int index, Object value) {
    this.hint = index;
    this.value = value;
  }

  void update(Object value) {
    this.value = value;
  }

  private Object itemOf(JSONArray array) {
    final int index = indexIn(array);
    return -1 == index ? null : array.opt(index);
  }

  private int position() {
    if (removed) {
      return -1;
    }
    final Object parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (!(parentValue instanceof JSONObject)) {
        return -1;
      }
      final Object keyValue = ((JSONObject) parentValue).opt(key);
      return keyValue instanceof JSONArray ? indexIn((JSONArray) keyValue) : -1;
    }
    return parentValue instanceof JSONArray ? indexIn((JSONArray) parentValue) : -1;
  }

  private static void appendText(Object json, StringBuilder text) {
    if (JSONObject.NULL.equals(json)) {
      return;
    }
    if (json instanceof JSONArray) {
      for (Object item : (JSONArray) json) {
        appendText(item, text);
      }
    } else if (json instanceof JSONObject) {
      final JSONObject object = (JSONObject) json;
      for (String key : object.keySet()) {
        appendText(object.opt(key), text);
      }
    } else if (json instanceof Number) {
      text.append(JSONObject.numberToString((Number) json));
    } else {
      text.append(json);
    }
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof JsonJsonNode)) {
      return false;
    }
    final JsonJsonNode that = (JsonJsonNode) o;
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
    return name + '=' + JSONObject.valueToString(get());
  }
}
