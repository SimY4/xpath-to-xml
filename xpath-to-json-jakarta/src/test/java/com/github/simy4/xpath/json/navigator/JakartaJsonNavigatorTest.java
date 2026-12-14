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
package com.github.simy4.xpath.json.navigator;

import com.github.simy4.xpath.XmlBuilderException;
import jakarta.json.Json;
import jakarta.json.JsonNumber;
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;

import java.io.StringReader;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JakartaJsonNavigatorTest {

  private static final JsonProvider PROVIDER = JsonProvider.provider();

  private static JsonValue json(String json) {
    try (var reader = Json.createReader(new StringReader(json))) {
      return reader.readValue();
    }
  }

  private static void assertJson(JakartaJsonNode actual, String expected) {
    assertThat(actual.toJson(PROVIDER)).isEqualTo(json(expected));
  }

  private static List<JakartaJsonNode> list(Iterable<? extends JakartaJsonNode> nodes) {
    final List<JakartaJsonNode> list = new ArrayList<>();
    nodes.forEach(list::add);
    return list;
  }

  private JakartaJsonNode root;
  private JakartaJsonNavigator navigator;

  private void given(String document) {
    root = JakartaJsonNode.root(json(document));
    navigator = new JakartaJsonNavigator(PROVIDER, root);
  }

  private JakartaJsonNode child(JakartaJsonNode parent, int index) {
    return list(navigator.elementsOf(parent)).get(index);
  }

  /** Looks a child up by key, independent of key order. */
  private JakartaJsonNode child(JakartaJsonNode parent, String key) {
    return list(navigator.elementsOf(parent)).stream()
        .filter(child -> key.equals(child.getName().getLocalPart()))
        .findFirst()
        .orElseThrow();
  }

  @Test
  void shouldReturnRootAndNoParentForRoot() {
    given("{}");

    assertThat(navigator.root()).isSameAs(root);
    assertThat(navigator.parentOf(root)).isNull();
    assertThat(root.getName()).isEqualTo(new QName("#document"));
  }

  @Test
  void shouldExpandArraysUnderKeysIntoNamedSiblings() {
    given("{\"a\": [\"x\", {\"b\": \"y\"}], \"c\": \"z\"}");

    var children = list(navigator.elementsOf(root));

    assertThat(children)
        .extracting(JakartaJsonNode::getName)
        .containsExactlyInAnyOrder(new QName("a"), new QName("a"), new QName("c"));
    assertThat(children)
        .extracting(JakartaJsonNode::getText)
        .containsExactlyInAnyOrder("x", "y", "z");
    assertThat(children).allSatisfy(child -> assertThat(navigator.parentOf(child)).isSameAs(root));
  }

  @Test
  void shouldTraverseNestedArrayItemsAsAnonymousElements() {
    given("{\"m\": [[1, 2]]}");

    var items = list(navigator.elementsOf(child(root, 0)));

    assertThat(items).extracting(JakartaJsonNode::getText).containsExactly("1", "2");
    assertThat(items).extracting(JakartaJsonNode::getName).containsOnly(JakartaJsonNode.ANONYMOUS);
  }

  @Test
  void shouldTraverseRootArrayItemsAsAnonymousElements() {
    given("[\"x\", \"y\"]");

    assertThat(list(navigator.elementsOf(root)))
        .extracting(JakartaJsonNode::getName)
        .containsExactly(JakartaJsonNode.ANONYMOUS, JakartaJsonNode.ANONYMOUS);
  }

  @Test
  void shouldNotTraverseScalars() {
    given("{\"a\": \"x\"}");

    assertThat(navigator.elementsOf(child(root, 0))).isEmpty();
    assertThat(navigator.attributesOf(child(root, 0))).isEmpty();
  }

  @Test
  void shouldExposeOnlyScalarKeysAsAttributes() {
    given("{\"s\": \"x\", \"n\": 1, \"b\": true, \"z\": null, \"o\": {}, \"a\": [\"y\"]}");

    assertThat(list(navigator.attributesOf(root)))
        .extracting(JakartaJsonNode::getName)
        .containsExactlyInAnyOrder(new QName("s"), new QName("n"), new QName("b"), new QName("z"));
  }

  @Test
  void shouldSnapshotChildrenSoTheyCanBeRemovedWhileIterating() {
    given("{\"a\": \"1\", \"b\": \"2\", \"c\": [\"3\", \"4\"]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertJson(root, "{\"c\": []}");
  }

  @Test
  void shouldKeepArrayItemNodesValidAfterInsertsAndRemoves() {
    given("{\"a\": [\"x\", \"y\", \"z\"]}");
    var z = child(root, 2);
    var x = child(root, 0);

    navigator.remove(x);
    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("a")));

    assertThat(z.toJson(PROVIDER)).isEqualTo(Json.createValue("z"));
    navigator.setText(z, "zz");
    assertJson(root, "{\"a\": [{}, \"y\", \"zz\"]}");
  }

  @Test
  void shouldPromoteSingleValueToArrayOnRepeatedChild() {
    given("{\"a\": {\"b\": \"1\"}}");
    var a = child(root, 0);

    var second = navigator.createElement(root, new QName("a"));
    navigator.appendChild(root, second);

    assertJson(root, "{\"a\": [{\"b\": \"1\"}, {}]}");
    assertThat(a.getText()).isEqualTo("1");
    assertJson(second, "{}");
  }

  @Test
  void shouldPromoteSingleValueToArrayOnSameKeySiblings() {
    given("{\"a\": \"x\"}");
    var a = child(root, 0);

    navigator.appendPrev(a, navigator.createElement(root, new QName("a")));
    navigator.appendNext(a, navigator.createElement(root, new QName("a")));

    assertJson(root, "{\"a\": [{}, \"x\", {}]}");
    assertThat(a.toJson(PROVIDER)).isEqualTo(Json.createValue("x"));
  }

  @Test
  void shouldAddDifferentKeySiblingAsAnotherKey() {
    given("{\"a\": \"x\"}");

    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("b")));

    assertJson(root, "{\"a\": \"x\", \"b\": {}}");
  }

  @Test
  void shouldInsertAnonymousSiblings() {
    given("[\"x\"]");
    var x = child(root, 0);

    navigator.appendPrev(x, navigator.createElement(root, JakartaJsonNode.ANONYMOUS));
    navigator.appendNext(x, navigator.createElement(root, JakartaJsonNode.ANONYMOUS));

    assertJson(root, "[{}, \"x\", {}]");
  }

  @Test
  void shouldFailToMixAnonymousAndNamedSiblings() {
    given("{\"m\": [[\"x\"]]}");
    var item = child(child(root, 0), 0);
    var named = navigator.createElement(root, new QName("a"));
    var anonymous = navigator.createElement(root, JakartaJsonNode.ANONYMOUS);

    assertThatThrownBy(() -> navigator.appendNext(item, named))
        .isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(() -> navigator.appendNext(child(root, 0), anonymous))
        .isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(() -> navigator.appendChild(root, anonymous))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToInsertSiblingsOfRootOrDetachedNode() {
    given("{}");
    var detached = navigator.createElement(root, new QName("a"));

    assertThatThrownBy(
            () -> navigator.appendNext(root, navigator.createElement(root, new QName("a"))))
        .isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(
            () -> navigator.appendPrev(detached, navigator.createElement(root, new QName("a"))))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToAttachNodeTwice() {
    given("{}");
    var a = navigator.createElement(root, new QName("a"));
    navigator.appendChild(root, a);

    assertThatThrownBy(() -> navigator.appendChild(root, a))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldPromoteNullParentToObject() {
    given("{\"a\": null}");

    navigator.appendChild(child(root, 0), navigator.createElement(root, new QName("b")));

    assertJson(root, "{\"a\": {\"b\": {}}}");
  }

  @Test
  void shouldFailToAppendChildToNullDocument() {
    given("null");

    assertThatThrownBy(
            () -> navigator.appendChild(root, navigator.createElement(root, new QName("a"))))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToAppendChildToArray() {
    given("[]");

    assertThatThrownBy(
            () -> navigator.appendChild(root, navigator.createElement(root, new QName("a"))))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldCreateDetachedAttributeWithEmptyString() {
    given("{}");

    var attribute = navigator.createAttribute(root, new QName("a"));

    assertThat(attribute.toJson(PROVIDER)).isEqualTo(Json.createValue(""));
    assertJson(root, "{}");
  }

  @Test
  void shouldFailToCreateAnonymousAttribute() {
    given("{}");

    assertThatThrownBy(() -> navigator.createAttribute(root, JakartaJsonNode.ANONYMOUS))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToCreateNamespacedNodes() {
    given("{}");
    var name = new QName("http://www.example.com/my", "a", "my");

    assertThatThrownBy(() -> navigator.createElement(root, name))
        .isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(() -> navigator.createAttribute(root, name))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldSetTextOnDetachedNode() {
    given("{}");
    var a = navigator.createElement(root, new QName("a"));

    navigator.setText(a, "x");
    navigator.appendChild(root, a);

    assertJson(root, "{\"a\": \"x\"}");
  }

  @Test
  void shouldKeepNumberAndBooleanTypesWhenTextParses() {
    given("{\"n\": 1, \"f\": 1.5, \"b\": true, \"s\": \"1\"}");
    navigator.setText(child(root, "n"), "-2e3");
    navigator.setText(child(root, "f"), "01");
    navigator.setText(child(root, "b"), "false");
    navigator.setText(child(root, "s"), "2");

    assertJson(root, "{\"n\": -2e3, \"f\": \"01\", \"b\": false, \"s\": \"2\"}");
    assertThat(child(root, "n").toJson(PROVIDER)).isInstanceOf(JsonNumber.class);
  }

  @Test
  void shouldReplaceBooleanWithStringWhenTextIsNotBoolean() {
    given("{\"b\": true}");

    navigator.setText(child(root, 0), "yes");

    assertJson(root, "{\"b\": \"yes\"}");
  }

  @Test
  void shouldReplaceEmptyArrayAndNullWithText() {
    given("[[], null]");
    var children = list(navigator.elementsOf(root));

    navigator.setText(children.get(0), "x");
    navigator.setText(children.get(1), "y");

    assertJson(root, "[\"x\", \"y\"]");
  }

  @Test
  void shouldFailToSetTextOnNonEmptyArrayOrRoot() {
    given("[[1]]");

    assertThatThrownBy(() -> navigator.setText(child(root, 0), "x"))
        .isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(() -> navigator.setText(root, "x")).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldFailToSetTextOnRemovedArrayItem() {
    given("{\"a\": [\"x\"]}");
    var a = child(root, 0);
    navigator.remove(a);

    assertThatThrownBy(() -> navigator.setText(a, "y")).isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldIgnoreRemovalOfAlreadyRemovedNodes() {
    given("{\"a\": \"x\", \"b\": [\"y\"], \"c\": [[\"z\"]]}");
    var anonymous = child(child(root, "c"), 0);

    for (var node : List.of(child(root, "a"), child(root, "b"), anonymous)) {
      navigator.remove(node);
      navigator.remove(node);
    }

    assertJson(root, "{\"b\": [], \"c\": [[]]}");
  }

  @Test
  void shouldFailToRemoveRootOrDetachedNode() {
    given("{}");

    assertThatThrownBy(() -> navigator.remove(root)).isInstanceOf(XmlBuilderException.class);
    assertThatThrownBy(() -> navigator.remove(navigator.createElement(root, new QName("a"))))
        .isInstanceOf(XmlBuilderException.class);
  }

  @Test
  void shouldTreatNodesAtTheSameLocationAsEqual() {
    given("{\"a\": [\"x\", \"y\"], \"b\": \"z\"}");
    var first = list(navigator.elementsOf(root));
    var second = list(navigator.elementsOf(root));

    assertThat(first).isEqualTo(second);
    assertThat(first)
        .extracting(JakartaJsonNode::hashCode)
        .isEqualTo(second.stream().map(JakartaJsonNode::hashCode).toList());
    var items = first.stream().filter(node -> "a".equals(node.getName().getLocalPart())).toList();
    assertThat(items.get(0)).isNotEqualTo(items.get(1));
    assertThat(child(root, "b")).isNotEqualTo(list(navigator.attributesOf(root)).get(0));
  }

  @Test
  void shouldTreatOnlySameRootOrDetachedInstanceAsEqual() {
    given("{}");
    var detached = navigator.createElement(root, new QName("a"));

    assertThat(root)
        .isEqualTo(navigator.root())
        .isNotEqualTo(JakartaJsonNode.root(json("{}")))
        .isNotEqualTo("{}");
    assertThat(detached).isNotEqualTo(navigator.createElement(root, new QName("a")));
  }

  @Test
  void shouldConcatenateDescendantScalarsAsText() {
    given("{\"a\": [{\"b\": \"x\"}, null, [1, true]]}");

    assertThat(root.getText()).isEqualTo("x1true");
  }

  @Test
  void shouldRenderNodes() {
    given("{\"a\": \"x\", \"b\": [[\"y\"]]}");

    assertThat(child(root, "a")).hasToString("a=\"x\"");
    assertThat(list(navigator.attributesOf(root)).get(0)).hasToString("@a=\"x\"");
    assertThat(child(child(root, "b"), 0)).hasToString("ANONYMOUS=\"y\"");
  }

  @Test
  void shouldTreatNullKeysAsScalarAttributesAndEmptyText() {
    given("{\"a\": null}");

    assertThat(list(navigator.attributesOf(root)))
        .extracting(JakartaJsonNode::getText)
        .containsExactly("");
  }

  @Test
  void shouldRenderNumbersAsProviderDoes() {
    given("{\"a\": [1, 2.50, true, \"s\"]}");

    assertThat(root.getText()).isEqualTo("12.50trues");
  }

  @Test
  void shouldParseNumbersAsProviderDoes() {
    given("{\"i\": 1, \"d\": 1}");

    navigator.setText(child(root, "i"), "10000000000");
    navigator.setText(child(root, "d"), "2.50");

    assertJson(root, "{\"i\": 10000000000, \"d\": 2.50}");
    assertThat(child(root, "d").toJson(PROVIDER))
        .isEqualTo(Json.createValue(new BigDecimal("2.50")))
        .isNotEqualTo(Json.createValue(new BigDecimal("2.5")));
  }

  @Test
  void shouldRemoveSharedValueItems() {
    given("{\"a\": [true, true, 1, 1, null, null]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertJson(root, "{\"a\": []}");
  }

  @Test
  void shouldNotModifyInputDocument() {
    var input = json("{\"a\": [\"x\"]}");
    root = JakartaJsonNode.root(input);
    navigator = new JakartaJsonNavigator(PROVIDER, root);

    navigator.remove(child(root, 0));

    assertThat(input).isEqualTo(json("{\"a\": [\"x\"]}"));
    assertJson(root, "{\"a\": []}");
  }

  @Test
  void shouldConvertRemovedNodeToNull() {
    given("{\"a\": \"x\"}");
    var a = child(root, 0);

    navigator.remove(a);

    assertThat(a.toJson(PROVIDER)).isNull();
  }
}
