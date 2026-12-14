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
package com.github.simy4.xpath.expr;

import com.github.simy4.xpath.util.TestNode;
import com.github.simy4.xpath.view.BooleanView;
import com.github.simy4.xpath.view.LiteralView;
import com.github.simy4.xpath.view.NodeSetView;
import com.github.simy4.xpath.view.NodeView;
import com.github.simy4.xpath.view.NumberView;
import com.github.simy4.xpath.view.View;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static com.github.simy4.xpath.util.TestNode.node;
import static org.assertj.core.api.Assertions.assertThat;

class ComparisonsTest {

  private static View<TestNode> nodes(String... values) {
    return NodeSetView.of(Arrays.stream(values).map(TestNode::node).toList(), n -> true);
  }

  private static View<TestNode> singleNode(String value) {
    return new NodeView<>(node(value));
  }

  private static View<TestNode> literal(String literal) {
    return new LiteralView<>(literal);
  }

  private static View<TestNode> number(double number) {
    return new NumberView<>(number);
  }

  @Test
  void nodeSetShouldEqualWhenAnyNodeEquals() {
    assertThat(Comparisons.equal(nodes("a", "b"), literal("b"))).isTrue();
    assertThat(Comparisons.equal(literal("b"), nodes("a", "b"))).isTrue();
    assertThat(Comparisons.equal(nodes("1", "2"), number(2.0))).isTrue();
    assertThat(Comparisons.equal(nodes("a", "b"), literal("c"))).isFalse();
  }

  @Test
  void nodeSetsShouldEqualWhenAnyPairEquals() {
    assertThat(Comparisons.equal(nodes("a", "b"), nodes("c", "b"))).isTrue();
    assertThat(Comparisons.equal(nodes("a", "b"), nodes("c", "d"))).isFalse();
  }

  @Test
  void nodeSetShouldNotEqualWhenAnyNodeDiffers() {
    assertThat(Comparisons.notEqual(nodes("a", "b"), literal("a"))).isTrue();
    assertThat(Comparisons.notEqual(nodes("a", "a"), literal("a"))).isFalse();
    assertThat(Comparisons.notEqual(nodes("a", "b"), nodes("a", "b"))).isTrue();
    assertThat(Comparisons.notEqual(nodes("a"), nodes("a"))).isFalse();
  }

  @Test
  void emptyNodeSetShouldNeitherEqualNorNotEqualValues() {
    assertThat(Comparisons.equal(nodes(), literal(""))).isFalse();
    assertThat(Comparisons.notEqual(nodes(), literal(""))).isFalse();
    assertThat(Comparisons.equal(nodes(), nodes())).isFalse();
    assertThat(Comparisons.relate(nodes(), number(0.0), (l, r) -> l <= r)).isFalse();
  }

  @Test
  void nodeSetShouldCompareToBooleanAsBoolean() {
    assertThat(Comparisons.equal(nodes("0"), BooleanView.of(true))).isTrue();
    assertThat(Comparisons.equal(nodes(), BooleanView.of(false))).isTrue();
    assertThat(Comparisons.notEqual(nodes(), BooleanView.of(true))).isTrue();
    assertThat(Comparisons.relate(nodes("5"), BooleanView.of(true), (l, r) -> l > r)).isFalse();
    assertThat(Comparisons.relate(BooleanView.of(true), nodes(), (l, r) -> l > r)).isTrue();
  }

  @Test
  void valuesShouldCompareAsNumbersWhenEitherIsNumber() {
    assertThat(Comparisons.equal(literal("1"), number(1.0))).isTrue();
    assertThat(Comparisons.equal(number(1.0), literal("1"))).isTrue();
    assertThat(Comparisons.equal(singleNode("1"), number(1.0))).isTrue();
    assertThat(Comparisons.equal(literal("1"), literal("1.0"))).isFalse();
  }

  @Test
  void valuesShouldCompareToBooleanAsBoolean() {
    assertThat(Comparisons.equal(literal("x"), BooleanView.of(true))).isTrue();
    assertThat(Comparisons.equal(number(0.0), BooleanView.of(false))).isTrue();
  }

  @Test
  void nodeSetShouldRelateWhenAnyNodeRelates() {
    assertThat(Comparisons.relate(nodes("1", "5"), number(3.0), (l, r) -> l > r)).isTrue();
    assertThat(Comparisons.relate(nodes("1", "5"), number(3.0), (l, r) -> l < r)).isTrue();
    assertThat(Comparisons.relate(nodes("1", "2"), number(3.0), (l, r) -> l > r)).isFalse();
    assertThat(Comparisons.relate(nodes("1", "5"), nodes("4"), (l, r) -> l > r)).isTrue();
  }

  @Test
  void notANumberShouldNeverCompare() {
    assertThat(Comparisons.relate(nodes("x"), number(5.0), (l, r) -> l > r)).isFalse();
    assertThat(Comparisons.relate(nodes("x"), number(5.0), (l, r) -> l < r)).isFalse();
    assertThat(Comparisons.equal(number(Double.NaN), number(Double.NaN))).isFalse();
    assertThat(Comparisons.notEqual(number(Double.NaN), number(Double.NaN))).isTrue();
  }
}
