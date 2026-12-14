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
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;

import javax.xml.namespace.QName;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Location of a Jakarta JSON value seen as an XML node.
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
 * Values are a mutable mirror of the document: {@link Map}s, {@link List}s and the original scalar
 * {@link jakarta.json.JsonValue}s.
 *
 * @author Alex Simkin
 * @since 3.0
 */
public final class JakartaJsonNode implements Node {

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
  private JakartaJsonNode parent;
  private Object value;
  private int hint;
  private boolean attached;
  private boolean removed;

  private JakartaJsonNode(
      Kind kind,
      JakartaJsonNode parent,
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
   * Creates document node over a mutable mirror of given JSON document.
   *
   * @param root JSON document
   * @return document node
   */
  public static JakartaJsonNode root(JsonValue root) {
    return new JakartaJsonNode(Kind.ROOT, null, null, false, -1, MutableJson.of(root), true);
  }

  /**
   * Converts the current state of this node's mirror back to an immutable JSON value.
   *
   * @param provider JSON provider to build values with
   * @return JSON value or {@code null} if the node no longer exists
   */
  public JsonValue toJson(JsonProvider provider) {
    final Object current = get();
    return null == current ? null : MutableJson.toJson(provider, current);
  }

  static JakartaJsonNode keyed(
      JakartaJsonNode parent, String key, int index, Object value, boolean attribute) {
    return new JakartaJsonNode(Kind.KEYED, parent, key, attribute, index, value, true);
  }

  static JakartaJsonNode anonymous(JakartaJsonNode parent, int index, Object value) {
    return new JakartaJsonNode(Kind.ANONYMOUS, parent, null, false, index, value, true);
  }

  static JakartaJsonNode detachedKeyed(
      JakartaJsonNode parent, String key, Object value, boolean attribute) {
    return new JakartaJsonNode(Kind.KEYED, parent, key, attribute, -1, value, false);
  }

  static JakartaJsonNode detachedAnonymous(JakartaJsonNode parent, Object value) {
    return new JakartaJsonNode(Kind.ANONYMOUS, parent, null, false, -1, value, false);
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
   * Current value of this node in the mutable mirror.
   *
   * @return mirror value or {@code null} if the node no longer exists
   */
  Object get() {
    if (removed) {
      return null;
    }
    if (Kind.ROOT == kind || !attached) {
      return value;
    }
    final Object parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (!MutableJson.isObject(parentValue)) {
        return null;
      }
      final Object keyValue = MutableJson.object(parentValue).get(key);
      return MutableJson.isArray(keyValue) ? itemOf(MutableJson.array(keyValue)) : keyValue;
    }
    return MutableJson.isArray(parentValue) ? itemOf(MutableJson.array(parentValue)) : null;
  }

  JakartaJsonNode getParent() {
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
  int indexIn(List<Object> array) {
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

  void attach(JakartaJsonNode parent, int index) {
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

  private Object itemOf(List<Object> array) {
    final int index = indexIn(array);
    return -1 == index ? null : array.get(index);
  }

  private int position() {
    if (removed) {
      return -1;
    }
    final Object parentValue = parent.get();
    if (Kind.KEYED == kind) {
      if (!MutableJson.isObject(parentValue)) {
        return -1;
      }
      final Object keyValue = MutableJson.object(parentValue).get(key);
      return MutableJson.isArray(keyValue) ? indexIn(MutableJson.array(keyValue)) : -1;
    }
    return MutableJson.isArray(parentValue) ? indexIn(MutableJson.array(parentValue)) : -1;
  }

  private static void appendText(Object json, StringBuilder text) {
    if (MutableJson.isNull(json)) {
      return;
    }
    if (MutableJson.isArray(json)) {
      for (Object item : MutableJson.array(json)) {
        appendText(item, text);
      }
    } else if (MutableJson.isObject(json)) {
      for (Object value : MutableJson.object(json).values()) {
        appendText(value, text);
      }
    } else {
      text.append(MutableJson.text(json));
    }
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof JakartaJsonNode)) {
      return false;
    }
    final JakartaJsonNode that = (JakartaJsonNode) o;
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
