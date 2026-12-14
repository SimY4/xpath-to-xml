/*
 * Copyright 2018-2026 Alex Simkin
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

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.navigator.Navigator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Gson model navigator.
 *
 * <p>Maps JSON onto the XPath data model as natural JSON: an object key is a child element, an
 * array under a key holds repeated sibling elements of that name, keys with scalar values are also
 * attributes, and items of arrays not stored under a key are anonymous elements.
 *
 * @author Alex Simkin
 * @since 1.0
 */
public class GsonNavigator implements Navigator<GsonNode> {

  private static final Pattern JSON_NUMBER =
      Pattern.compile("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?");

  private final GsonNode json;

  public GsonNavigator(GsonNode json) {
    this.json = json;
  }

  @Override
  public GsonNode root() {
    return json;
  }

  @Override
  public GsonNode parentOf(GsonNode node) {
    return node.getParent();
  }

  @Override
  public Iterable<? extends GsonNode> elementsOf(GsonNode parent) {
    final JsonElement value = parent.get();
    if (null == value) {
      return Collections.emptyList();
    }
    final List<GsonNode> children = new ArrayList<>();
    if (value.isJsonObject()) {
      for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet()) {
        final JsonElement child = entry.getValue();
        if (child.isJsonArray()) {
          final JsonArray items = child.getAsJsonArray();
          for (int i = 0; i < items.size(); i++) {
            children.add(GsonNode.keyed(parent, entry.getKey(), i, items.get(i), false));
          }
        } else {
          children.add(GsonNode.keyed(parent, entry.getKey(), -1, child, false));
        }
      }
    } else if (value.isJsonArray()) {
      final JsonArray items = value.getAsJsonArray();
      for (int i = 0; i < items.size(); i++) {
        children.add(GsonNode.anonymous(parent, i, items.get(i)));
      }
    }
    return children;
  }

  @Override
  public Iterable<? extends GsonNode> attributesOf(GsonNode parent) {
    final JsonElement value = parent.get();
    if (null == value || !value.isJsonObject()) {
      return Collections.emptyList();
    }
    final List<GsonNode> attributes = new ArrayList<>();
    for (Map.Entry<String, JsonElement> entry : value.getAsJsonObject().entrySet()) {
      final JsonElement child = entry.getValue();
      if (child.isJsonPrimitive() || child.isJsonNull()) {
        attributes.add(GsonNode.keyed(parent, entry.getKey(), -1, child, true));
      }
    }
    return attributes;
  }

  @Override
  public GsonNode createAttribute(GsonNode parent, QName attribute) throws XmlBuilderException {
    checkName(attribute);
    if (GsonNode.ANONYMOUS.equals(attribute)) {
      throw new XmlBuilderException("Unable to create anonymous attribute");
    }
    return GsonNode.detachedKeyed(parent, attribute.getLocalPart(), new JsonPrimitive(""), true);
  }

  @Override
  public GsonNode createElement(GsonNode parent, QName element) throws XmlBuilderException {
    checkName(element);
    return GsonNode.ANONYMOUS.equals(element)
        ? GsonNode.detachedAnonymous(parent, new JsonObject())
        : GsonNode.detachedKeyed(parent, element.getLocalPart(), new JsonObject(), false);
  }

  @Override
  public void setText(GsonNode node, String text) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to set text to JSON document root");
    }
    final JsonElement current = node.get();
    final JsonElement replacement;
    if (null == current || current.isJsonNull() || isEmptyContainer(current)) {
      replacement = new JsonPrimitive(text);
    } else if (current.isJsonPrimitive()) {
      replacement = typed(current.getAsJsonPrimitive(), text);
    } else {
      throw new XmlBuilderException(
          "Unable to set text to non-empty JSON "
              + (current.isJsonObject() ? "object" : "array")
              + ": "
              + node);
    }
    replace(node, replacement);
  }

  @Override
  public void appendChild(GsonNode parent, GsonNode node) throws XmlBuilderException {
    checkDetached(node);
    if (node.isAnonymous()) {
      throw new XmlBuilderException("Unable to append anonymous JSON element to " + parent);
    }
    JsonElement parentValue = parent.get();
    if (null == parentValue || parentValue.isJsonNull()) {
      if (parent.isRoot()) {
        throw new XmlBuilderException("Unable to append child to null JSON document");
      }
      replace(parent, new JsonObject());
      parentValue = parent.get();
    }
    if (!parentValue.isJsonObject()) {
      throw new XmlBuilderException(
          "Unable to append " + node.getKey() + " to non-object JSON: " + parent);
    }
    final JsonObject object = parentValue.getAsJsonObject();
    final String key = node.getKey();
    final JsonElement existing = object.get(key);
    if (null == existing) {
      object.add(key, node.value());
      node.attach(parent, -1);
    } else if (node.isAttribute()) {
      throw new XmlBuilderException(
          "Unable to create attribute " + key + ": key already holds " + existing);
    } else if (existing.isJsonArray()) {
      final JsonArray items = existing.getAsJsonArray();
      items.add(node.value());
      node.attach(parent, items.size() - 1);
    } else {
      final JsonArray items = new JsonArray();
      items.add(existing);
      items.add(node.value());
      object.add(key, items);
      node.attach(parent, 1);
    }
  }

  @Override
  public void appendNext(GsonNode node, GsonNode append) throws XmlBuilderException {
    insertSibling(node, append, true);
  }

  @Override
  public void appendPrev(GsonNode node, GsonNode prepend) throws XmlBuilderException {
    insertSibling(node, prepend, false);
  }

  @Override
  public void remove(GsonNode node) throws XmlBuilderException {
    if (node.isRoot()) {
      throw new XmlBuilderException("Unable to remove JSON document root");
    }
    if (!node.isAttached()) {
      throw new XmlBuilderException("Unable to remove detached JSON node " + node);
    }
    // removal below locates the value by node index hint and identity, not via the removed flag
    node.markRemoved();
    final JsonElement parentValue = node.getParent().get();
    if (null == parentValue) {
      return;
    }
    if (node.isKeyed()) {
      if (!parentValue.isJsonObject()) {
        return;
      }
      final JsonObject object = parentValue.getAsJsonObject();
      final JsonElement existing = object.get(node.getKey());
      if (null != existing && existing.isJsonArray()) {
        removeFrom(existing.getAsJsonArray(), node);
      } else if (null != existing) {
        object.remove(node.getKey());
      }
    } else if (parentValue.isJsonArray()) {
      removeFrom(parentValue.getAsJsonArray(), node);
    }
  }

  private void insertSibling(GsonNode node, GsonNode sibling, boolean after)
      throws XmlBuilderException {
    checkDetached(sibling);
    if (node.isRoot() || !node.isAttached()) {
      throw new XmlBuilderException("Unable to insert sibling of " + node);
    }
    final GsonNode parent = node.getParent();
    if (node.isAnonymous() != sibling.isAnonymous()) {
      // anonymous items and keyed values never share a container
      throw new XmlBuilderException("Unable to insert " + sibling + " next to " + node);
    }
    if (node.isKeyed() && !node.getKey().equals(sibling.getKey())) {
      // object keys are unordered: a sibling with a different key is just another key
      appendChild(parent, sibling);
      return;
    }
    final JsonElement parentValue = parent.get();
    if (null == parentValue
        || (node.isAnonymous() ? !parentValue.isJsonArray() : !parentValue.isJsonObject())) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (node.isAnonymous()) {
      insertNextTo(parentValue.getAsJsonArray(), node, sibling, after);
      return;
    }
    final JsonObject object = parentValue.getAsJsonObject();
    final JsonElement existing = object.get(node.getKey());
    if (null == existing) {
      throw new XmlBuilderException("Unable to insert sibling of removed JSON node " + node);
    }
    if (existing.isJsonArray()) {
      insertNextTo(existing.getAsJsonArray(), node, sibling, after);
    } else {
      final JsonArray items = new JsonArray();
      if (after) {
        items.add(existing);
        items.add(sibling.value());
      } else {
        items.add(sibling.value());
        items.add(existing);
      }
      object.add(node.getKey(), items);
      sibling.attach(parent, after ? 1 : 0);
      node.relocate(after ? 0 : 1, existing);
    }
  }

  private void replace(GsonNode node, JsonElement replacement) throws XmlBuilderException {
    if (!node.isAttached()) {
      node.update(replacement);
      return;
    }
    final JsonElement parentValue = node.getParent().get();
    if (node.isKeyed()) {
      final JsonObject object = parentValue.getAsJsonObject();
      final JsonElement existing = object.get(node.getKey());
      if (null != existing && existing.isJsonArray()) {
        final JsonArray items = existing.getAsJsonArray();
        final int index = indexOf(node, items);
        items.set(index, replacement);
        node.relocate(index, replacement);
      } else {
        object.add(node.getKey(), replacement);
        node.update(replacement);
      }
    } else {
      final JsonArray items = parentValue.getAsJsonArray();
      final int index = indexOf(node, items);
      items.set(index, replacement);
      node.relocate(index, replacement);
    }
  }

  private static int indexOf(GsonNode node, JsonArray items) throws XmlBuilderException {
    final int index = node.indexIn(items);
    if (-1 == index) {
      throw new XmlBuilderException("JSON node no longer exists: " + node);
    }
    return index;
  }

  private static void insertNextTo(JsonArray items, GsonNode node, GsonNode sibling, boolean after)
      throws XmlBuilderException {
    final int index = indexOf(node, items);
    final int at = after ? index + 1 : index;
    insert(items, at, sibling.value());
    sibling.attach(node.getParent(), at);
    if (!after) {
      node.relocate(index + 1, items.get(index + 1));
    }
  }

  private static void removeFrom(JsonArray items, GsonNode node) {
    final int index = node.indexIn(items);
    if (-1 != index) {
      items.remove(index);
    }
  }

  /** Gson arrays have no positional insert: append and shift the tail right. */
  private static void insert(JsonArray items, int index, JsonElement element) {
    items.add(element);
    for (int i = items.size() - 1; i > index; i--) {
      items.set(i, items.get(i - 1));
    }
    items.set(index, element);
  }

  private static JsonPrimitive typed(JsonPrimitive current, String text) {
    if (current.isNumber() && JSON_NUMBER.matcher(text).matches()) {
      // parse as Gson does, so the value equals what reading the same JSON yields
      return JsonParser.parseString(text).getAsJsonPrimitive();
    }
    if (current.isBoolean() && ("true".equals(text) || "false".equals(text))) {
      return new JsonPrimitive(Boolean.valueOf(text));
    }
    return new JsonPrimitive(text);
  }

  private static boolean isEmptyContainer(JsonElement element) {
    return (element.isJsonObject() && element.getAsJsonObject().size() == 0)
        || (element.isJsonArray() && element.getAsJsonArray().size() == 0);
  }

  private static void checkName(QName name) throws XmlBuilderException {
    final String namespace = name.getNamespaceURI();
    if (!XMLConstants.NULL_NS_URI.equals(namespace)
        && !GsonNode.ANONYMOUS_NAMESPACE.equals(namespace)) {
      throw new XmlBuilderException("JSON keys cannot be namespaced: " + name);
    }
  }

  private static void checkDetached(GsonNode node) throws XmlBuilderException {
    if (node.isAttached()) {
      throw new XmlBuilderException("JSON node is already attached: " + node);
    }
  }
}
