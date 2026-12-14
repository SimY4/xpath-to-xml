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
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonJsonNavigatorTest {

  private static Object json(String json) {
    return new JSONTokener(json).nextValue();
  }

  private static void assertSimilar(Object actual, String expected) {
    var expectedJson = json(expected);
    var similar =
        actual instanceof JSONObject
            ? ((JSONObject) actual).similar(expectedJson)
            : ((JSONArray) actual).similar(expectedJson);
    assertThat(similar).as("%s is similar to %s", actual, expected).isTrue();
  }

  private static List<JsonJsonNode> list(Iterable<? extends JsonJsonNode> nodes) {
    final List<JsonJsonNode> list = new ArrayList<>();
    nodes.forEach(list::add);
    return list;
  }

  private JsonJsonNode root;
  private JsonJsonNavigator navigator;

  private void given(String document) {
    root = JsonJsonNode.root(json(document));
    navigator = new JsonJsonNavigator(root);
  }

  private JsonJsonNode child(JsonJsonNode parent, int index) {
    return list(navigator.elementsOf(parent)).get(index);
  }

  /** org.json keys are unordered: look children up by key in multi-key objects. */
  private JsonJsonNode child(JsonJsonNode parent, String key) {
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
        .extracting(JsonJsonNode::getName)
        .containsExactlyInAnyOrder(new QName("a"), new QName("a"), new QName("c"));
    assertThat(children).extracting(JsonJsonNode::getText).containsExactlyInAnyOrder("x", "y", "z");
    assertThat(children).allSatisfy(child -> assertThat(navigator.parentOf(child)).isSameAs(root));
  }

  @Test
  void shouldTraverseNestedArrayItemsAsAnonymousElements() {
    given("{\"m\": [[1, 2]]}");

    var items = list(navigator.elementsOf(child(root, 0)));

    assertThat(items).extracting(JsonJsonNode::getText).containsExactly("1", "2");
    assertThat(items).extracting(JsonJsonNode::getName).containsOnly(JsonJsonNode.ANONYMOUS);
  }

  @Test
  void shouldTraverseRootArrayItemsAsAnonymousElements() {
    given("[\"x\", \"y\"]");

    assertThat(list(navigator.elementsOf(root)))
        .extracting(JsonJsonNode::getName)
        .containsExactly(JsonJsonNode.ANONYMOUS, JsonJsonNode.ANONYMOUS);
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
        .extracting(JsonJsonNode::getName)
        .containsExactlyInAnyOrder(new QName("s"), new QName("n"), new QName("b"), new QName("z"));
  }

  @Test
  void shouldSnapshotChildrenSoTheyCanBeRemovedWhileIterating() {
    given("{\"a\": \"1\", \"b\": \"2\", \"c\": [\"3\", \"4\"]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertSimilar(root.get(), "{\"c\": []}");
  }

  @Test
  void shouldKeepArrayItemNodesValidAfterInsertsAndRemoves() {
    given("{\"a\": [\"x\", \"y\", \"z\"]}");
    var z = child(root, 2);
    var x = child(root, 0);

    navigator.remove(x);
    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("a")));

    assertThat(z.get()).isEqualTo("z");
    navigator.setText(z, "zz");
    assertSimilar(root.get(), "{\"a\": [{}, \"y\", \"zz\"]}");
  }

  @Test
  void shouldPromoteSingleValueToArrayOnRepeatedChild() {
    given("{\"a\": {\"b\": \"1\"}}");
    var a = child(root, 0);

    var second = navigator.createElement(root, new QName("a"));
    navigator.appendChild(root, second);

    assertSimilar(root.get(), "{\"a\": [{\"b\": \"1\"}, {}]}");
    assertThat(a.getText()).isEqualTo("1");
    assertSimilar(second.get(), "{}");
  }

  @Test
  void shouldPromoteSingleValueToArrayOnSameKeySiblings() {
    given("{\"a\": \"x\"}");
    var a = child(root, 0);

    navigator.appendPrev(a, navigator.createElement(root, new QName("a")));
    navigator.appendNext(a, navigator.createElement(root, new QName("a")));

    assertSimilar(root.get(), "{\"a\": [{}, \"x\", {}]}");
    assertThat(a.get()).isEqualTo("x");
  }

  @Test
  void shouldAddDifferentKeySiblingAsAnotherKey() {
    given("{\"a\": \"x\"}");

    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("b")));

    assertSimilar(root.get(), "{\"a\": \"x\", \"b\": {}}");
  }

  @Test
  void shouldInsertAnonymousSiblings() {
    given("[\"x\"]");
    var x = child(root, 0);

    navigator.appendPrev(x, navigator.createElement(root, JsonJsonNode.ANONYMOUS));
    navigator.appendNext(x, navigator.createElement(root, JsonJsonNode.ANONYMOUS));

    assertSimilar(root.get(), "[{}, \"x\", {}]");
  }

  @Test
  void shouldFailToMixAnonymousAndNamedSiblings() {
    given("{\"m\": [[\"x\"]]}");
    var item = child(child(root, 0), 0);
    var named = navigator.createElement(root, new QName("a"));
    var anonymous = navigator.createElement(root, JsonJsonNode.ANONYMOUS);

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

    assertSimilar(root.get(), "{\"a\": {\"b\": {}}}");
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

    assertThat(attribute.get()).isEqualTo("");
    assertSimilar(root.get(), "{}");
  }

  @Test
  void shouldFailToCreateAnonymousAttribute() {
    given("{}");

    assertThatThrownBy(() -> navigator.createAttribute(root, JsonJsonNode.ANONYMOUS))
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

    assertSimilar(root.get(), "{\"a\": \"x\"}");
  }

  @Test
  void shouldKeepNumberAndBooleanTypesWhenTextParses() {
    given("{\"n\": 1, \"f\": 1.5, \"b\": true, \"s\": \"1\"}");
    navigator.setText(child(root, "n"), "-2e3");
    navigator.setText(child(root, "f"), "01");
    navigator.setText(child(root, "b"), "false");
    navigator.setText(child(root, "s"), "2");

    assertSimilar(root.get(), "{\"n\": -2e3, \"f\": \"01\", \"b\": false, \"s\": \"2\"}");
    assertThat(child(root, "n").get()).isInstanceOf(Number.class);
  }

  @Test
  void shouldReplaceBooleanWithStringWhenTextIsNotBoolean() {
    given("{\"b\": true}");

    navigator.setText(child(root, 0), "yes");

    assertSimilar(root.get(), "{\"b\": \"yes\"}");
  }

  @Test
  void shouldReplaceEmptyArrayAndNullWithText() {
    given("[[], null]");
    var children = list(navigator.elementsOf(root));

    navigator.setText(children.get(0), "x");
    navigator.setText(children.get(1), "y");

    assertSimilar(root.get(), "[\"x\", \"y\"]");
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

    assertSimilar(root.get(), "{\"b\": [], \"c\": [[]]}");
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
        .extracting(JsonJsonNode::hashCode)
        .isEqualTo(second.stream().map(JsonJsonNode::hashCode).toList());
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
        .isNotEqualTo(JsonJsonNode.root(json("{}")))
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
        .extracting(JsonJsonNode::getText)
        .containsExactly("");
  }

  @Test
  void shouldRenderNumbersAsOrgJsonDoes() {
    given("{\"a\": [1, 2.50, 1e3, true, \"s\"]}");

    // the parsed literal is not kept: BigDecimal values render canonically
    assertThat(root.getText()).isEqualTo("12.51E+3trues");
  }

  @Test
  void shouldParseNumbersAsOrgJsonDoes() {
    given("{\"i\": 1, \"l\": 1, \"d\": 1}");
    navigator.setText(child(root, "i"), "7");
    navigator.setText(child(root, "l"), "10000000000");
    navigator.setText(child(root, "d"), "2.5");

    assertThat(child(root, "i").get()).isInstanceOf(Integer.class);
    assertThat(child(root, "l").get()).isInstanceOf(Long.class);
    assertThat(child(root, "d").get()).isInstanceOf(BigDecimal.class);
  }

  @Test
  void shouldRemoveSharedValueItems() {
    given("{\"a\": [true, true, 1, 1, null, null]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertSimilar(root.get(), "{\"a\": []}");
  }
}
