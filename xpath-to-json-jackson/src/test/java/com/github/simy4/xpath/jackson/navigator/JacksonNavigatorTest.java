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
package com.github.simy4.xpath.jackson.navigator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.github.simy4.xpath.XmlBuilderException;
import org.junit.jupiter.api.Test;

import javax.xml.namespace.QName;

import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JacksonNavigatorTest {

  private static final JsonMapper MAPPER = new JsonMapper();

  private static JsonNode json(String json) {
    try {
      return MAPPER.readTree(json);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<JacksonNode> list(Iterable<? extends JacksonNode> nodes) {
    final List<JacksonNode> list = new ArrayList<>();
    nodes.forEach(list::add);
    return list;
  }

  private JacksonNode root;
  private JacksonNavigator navigator;

  private void given(String document) {
    root = JacksonNode.root(json(document));
    navigator = new JacksonNavigator(root);
  }

  private JacksonNode child(JacksonNode parent, int index) {
    return list(navigator.elementsOf(parent)).get(index);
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
        .extracting(JacksonNode::getName)
        .containsExactly(new QName("a"), new QName("a"), new QName("c"));
    assertThat(children).extracting(JacksonNode::getText).containsExactly("x", "y", "z");
    assertThat(children).allSatisfy(child -> assertThat(navigator.parentOf(child)).isSameAs(root));
  }

  @Test
  void shouldTraverseNestedArrayItemsAsAnonymousElements() {
    given("{\"m\": [[1, 2]]}");

    var items = list(navigator.elementsOf(child(root, 0)));

    assertThat(items).extracting(JacksonNode::getText).containsExactly("1", "2");
    assertThat(items).extracting(JacksonNode::getName).containsOnly(JacksonNode.ANONYMOUS);
  }

  @Test
  void shouldTraverseRootArrayItemsAsAnonymousElements() {
    given("[\"x\", \"y\"]");

    assertThat(list(navigator.elementsOf(root)))
        .extracting(JacksonNode::getName)
        .containsExactly(JacksonNode.ANONYMOUS, JacksonNode.ANONYMOUS);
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
        .extracting(JacksonNode::getName)
        .containsExactly(new QName("s"), new QName("n"), new QName("b"), new QName("z"));
  }

  @Test
  void shouldSnapshotChildrenSoTheyCanBeRemovedWhileIterating() {
    given("{\"a\": \"1\", \"b\": \"2\", \"c\": [\"3\", \"4\"]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertThat(root.get()).isEqualTo(json("{\"c\": []}"));
  }

  @Test
  void shouldKeepArrayItemNodesValidAfterInsertsAndRemoves() {
    given("{\"a\": [\"x\", \"y\", \"z\"]}");
    var z = child(root, 2);
    var x = child(root, 0);

    navigator.remove(x);
    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("a")));

    assertThat(z.get()).isEqualTo(new TextNode("z"));
    navigator.setText(z, "zz");
    assertThat(root.get()).isEqualTo(json("{\"a\": [{}, \"y\", \"zz\"]}"));
  }

  @Test
  void shouldPromoteSingleValueToArrayOnRepeatedChild() {
    given("{\"a\": {\"b\": \"1\"}}");
    var a = child(root, 0);

    var second = navigator.createElement(root, new QName("a"));
    navigator.appendChild(root, second);

    assertThat(root.get()).isEqualTo(json("{\"a\": [{\"b\": \"1\"}, {}]}"));
    assertThat(a.getText()).isEqualTo("1");
    assertThat(second.get()).isEqualTo(json("{}"));
  }

  @Test
  void shouldPromoteSingleValueToArrayOnSameKeySiblings() {
    given("{\"a\": \"x\"}");
    var a = child(root, 0);

    navigator.appendPrev(a, navigator.createElement(root, new QName("a")));
    navigator.appendNext(a, navigator.createElement(root, new QName("a")));

    assertThat(root.get()).isEqualTo(json("{\"a\": [{}, \"x\", {}]}"));
    assertThat(a.get()).isEqualTo(new TextNode("x"));
  }

  @Test
  void shouldAddDifferentKeySiblingAsAnotherKey() {
    given("{\"a\": \"x\"}");

    navigator.appendPrev(child(root, 0), navigator.createElement(root, new QName("b")));

    assertThat(root.get()).isEqualTo(json("{\"a\": \"x\", \"b\": {}}"));
  }

  @Test
  void shouldInsertAnonymousSiblings() {
    given("[\"x\"]");
    var x = child(root, 0);

    navigator.appendPrev(x, navigator.createElement(root, JacksonNode.ANONYMOUS));
    navigator.appendNext(x, navigator.createElement(root, JacksonNode.ANONYMOUS));

    assertThat(root.get()).isEqualTo(json("[{}, \"x\", {}]"));
  }

  @Test
  void shouldFailToMixAnonymousAndNamedSiblings() {
    given("{\"m\": [[\"x\"]]}");
    var item = child(child(root, 0), 0);
    var named = navigator.createElement(root, new QName("a"));
    var anonymous = navigator.createElement(root, JacksonNode.ANONYMOUS);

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

    assertThat(root.get()).isEqualTo(json("{\"a\": {\"b\": {}}}"));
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

    assertThat(attribute.get()).isEqualTo(new TextNode(""));
    assertThat(json("{}")).isEqualTo(root.get());
  }

  @Test
  void shouldFailToCreateAnonymousAttribute() {
    given("{}");

    assertThatThrownBy(() -> navigator.createAttribute(root, JacksonNode.ANONYMOUS))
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

    assertThat(root.get()).isEqualTo(json("{\"a\": \"x\"}"));
  }

  @Test
  void shouldKeepNumberAndBooleanTypesWhenTextParses() {
    given("{\"n\": 1, \"f\": 1.5, \"b\": true, \"s\": \"1\"}");
    var children = list(navigator.elementsOf(root));

    navigator.setText(children.get(0), "-2e3");
    navigator.setText(children.get(1), "01");
    navigator.setText(children.get(2), "false");
    navigator.setText(children.get(3), "2");

    assertThat(root.get())
        .isEqualTo(json("{\"n\": -2e3, \"f\": \"01\", \"b\": false, \"s\": \"2\"}"));
    assertThat(children.get(0).get().isNumber()).isTrue();
  }

  @Test
  void shouldReplaceBooleanWithStringWhenTextIsNotBoolean() {
    given("{\"b\": true}");

    navigator.setText(child(root, 0), "yes");

    assertThat(root.get()).isEqualTo(json("{\"b\": \"yes\"}"));
  }

  @Test
  void shouldReplaceEmptyArrayAndNullWithText() {
    given("[[], null]");
    var children = list(navigator.elementsOf(root));

    navigator.setText(children.get(0), "x");
    navigator.setText(children.get(1), "y");

    assertThat(root.get()).isEqualTo(json("[\"x\", \"y\"]"));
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
    var children = list(navigator.elementsOf(root));
    var anonymous = child(children.get(2), 0);

    for (var node : List.of(children.get(0), children.get(1), anonymous)) {
      navigator.remove(node);
      navigator.remove(node);
    }

    assertThat(root.get()).isEqualTo(json("{\"b\": [], \"c\": [[]]}"));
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
        .extracting(JacksonNode::hashCode)
        .isEqualTo(second.stream().map(JacksonNode::hashCode).toList());
    assertThat(first.get(0)).isNotEqualTo(first.get(1));
    assertThat(first.get(2)).isNotEqualTo(list(navigator.attributesOf(root)).get(0));
  }

  @Test
  void shouldTreatOnlySameRootOrDetachedInstanceAsEqual() {
    given("{}");
    var detached = navigator.createElement(root, new QName("a"));

    assertThat(root)
        .isEqualTo(navigator.root())
        .isNotEqualTo(JacksonNode.root(json("{}")))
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

    assertThat(child(root, 0)).hasToString("a=\"x\"");
    assertThat(list(navigator.attributesOf(root)).get(0)).hasToString("@a=\"x\"");
    assertThat(child(child(root, 1), 0)).hasToString("ANONYMOUS=\"y\"");
  }

  @Test
  void shouldRemoveSharedSingletonItems() {
    given("{\"a\": [true, true, 1, 1, null, null]}");

    for (var child : navigator.elementsOf(root)) {
      navigator.remove(child);
    }

    assertThat(root.get()).isEqualTo(json("{\"a\": []}"));
  }

  @Test
  void shouldInsertNextToSharedSingletonItems() {
    given("{\"a\": [1, 1]}");
    var second = child(root, 1);

    navigator.appendPrev(second, navigator.createElement(root, new QName("a")));
    navigator.setText(second, "2");

    assertThat(root.get()).isEqualTo(json("{\"a\": [1, {}, 2]}"));
  }

  @Test
  void shouldParseNumbersAsJacksonDoes() {
    given("{\"i\": 1, \"l\": 1, \"d\": 1}");
    var children = list(navigator.elementsOf(root));

    navigator.setText(children.get(0), "7");
    navigator.setText(children.get(1), "10000000000");
    navigator.setText(children.get(2), "2.5");

    assertThat(children.get(0).get()).isInstanceOf(IntNode.class);
    assertThat(children.get(1).get()).isInstanceOf(LongNode.class);
    assertThat(children.get(2).get()).isInstanceOf(DoubleNode.class);
  }

  @Test
  void shouldKeepBigDecimalNumbers() throws JsonProcessingException {
    var mapper =
        JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build();
    root = JacksonNode.root(mapper.readTree("{\"d\": 1.5}"));
    navigator = new JacksonNavigator(root);

    navigator.setText(child(root, 0), "2.50");

    assertThat(child(root, 0).get()).isEqualTo(DecimalNode.valueOf(new BigDecimal("2.50")));
  }

  @Test
  void shouldReadNumberTextAsJacksonRendersIt() {
    given("{\"a\": [1, 2.5, true, \"s\"]}");

    assertThat(root.getText()).isEqualTo("12.5trues");
  }
}
