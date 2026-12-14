/*
 * Copyright 2017-2026 Alex Simkin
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

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.expr.axis.AxisResolver;
import com.github.simy4.xpath.expr.axis.SelfAxisResolver;
import com.github.simy4.xpath.navigator.Navigator;
import com.github.simy4.xpath.util.TestNode;
import com.github.simy4.xpath.view.BooleanView;
import com.github.simy4.xpath.view.NodeSetView;
import com.github.simy4.xpath.view.NodeView;
import com.github.simy4.xpath.view.NumberView;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.AdditionalAnswers;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import javax.xml.namespace.QName;

import java.util.stream.Stream;

import static com.github.simy4.xpath.util.TestNode.node;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AxisStepExprTest extends Assertions {

  private static final NodeView<TestNode> parentNode = new NodeView<>(node("node"));

  static Stream<Arguments> truthy() {
    return Stream.of(
        arguments(new LiteralExpr("2.0")),
        arguments(new EqualsExpr(new NumberExpr(1.0), new NumberExpr(1.0))),
        arguments(new AxisStepExpr(new SelfAxisResolver(new QName("*", "*")))));
  }

  static Stream<Arguments> falsy() {
    return Stream.of(
        arguments(new LiteralExpr("")),
        arguments(new NotEqualsExpr(new NumberExpr(1.0), new NumberExpr(1.0))));
  }

  @Mock private Navigator<TestNode> navigator;
  @Mock private AxisResolver axisResolver;
  @Mock private Expr predicate1;
  @Mock private Expr predicate2;
  @Captor private ArgumentCaptor<NodeView<TestNode>> predicate1ViewCaptor;
  @Captor private ArgumentCaptor<NodeView<TestNode>> predicate2ViewCaptor;

  private StepExpr stepExpr;

  @BeforeEach
  void setUp() {
    when(axisResolver.resolveAxis(any(), any(), anyBoolean())).thenReturn(NodeSetView.empty());
    when(axisResolver.createAxisNode(any(), any(), anyInt()))
        .thenAnswer(
            AdditionalAnswers.answer(
                (Navigator<TestNode> nav, NodeView<TestNode> node, Integer pos) ->
                    new NodeView<>(node("node"), pos)));
    when(predicate1.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(false));
    when(predicate2.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(false));
    stepExpr = new AxisStepExpr(axisResolver, asList(predicate1, predicate2));
  }

  @Test
  @DisplayName(
      "When axis resolved in a list of child nodes should match nodes via predicates chain")
  void shouldMatchNodeViaPredicatesChainWhenAxisResolvedInListOfChildNodes() {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));
    when(predicate1.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(true));
    when(predicate2.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(true));

    // when
    var result = stepExpr.resolve(navigator, parentNode, false);

    // then
    assertThatIterable(result).isNotEmpty();
    verify(predicate1).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(false));
    verify(predicate2).resolve(eq(navigator), predicate2ViewCaptor.capture(), eq(false));
    assertThatIterable(predicate1ViewCaptor.getValue())
        .extracting(NodeView::getPosition)
        .containsExactly(1);
    assertThatIterable(predicate2ViewCaptor.getValue())
        .extracting(NodeView::getPosition)
        .containsExactly(1);
  }

  @Test
  @DisplayName("When predicate list is empty should return nodes resolved by axis")
  void shouldReturnNodesResolvedByStepExprOnly() {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));
    stepExpr = new AxisStepExpr(axisResolver);

    // when
    var result = stepExpr.resolve(navigator, parentNode, false);

    // then
    assertThatIterable(result).isNotEmpty();
    verify(predicate1, never()).resolve(any(), any(), anyBoolean());
    verify(predicate2, never()).resolve(any(), any(), anyBoolean());
  }

  @Test
  @DisplayName("When traverse returns nothing should should short circuit resolve")
  void shouldShortCircuitWhenStepTraversalReturnsNothing() {
    // when
    var result = stepExpr.resolve(navigator, parentNode, false);

    // then
    assertThatIterable(result).isEmpty();
  }

  @Test
  @DisplayName("When predicate traverse returns nothing should should short circuit resolve")
  void shouldShortCircuitWhenPredicateTraversalReturnsNothing() {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));

    // when
    var result = stepExpr.resolve(navigator, parentNode, false);

    // then
    assertThatIterable(result).isEmpty();
    verify(predicate2, never()).resolve(any(), any(), anyBoolean());
  }

  @Test
  @DisplayName("When only axis is resolvable should create node and resolve predicates")
  void shouldCreateNodeAndResolvePredicatesWhenOnlyAxisIsResolvable() {
    // given
    when(axisResolver.resolveAxis(any(), any(), eq(true))).thenReturn(new NodeView<>(node("node")));
    when(predicate1.resolve(any(), any(), eq(true))).thenReturn(BooleanView.of(true));
    when(predicate2.resolve(any(), any(), eq(true))).thenReturn(BooleanView.of(true));

    // when
    var result = stepExpr.resolve(navigator, parentNode, true);

    // then
    assertThatIterable(result).isNotEmpty();
    var inOrder = inOrder(predicate1, predicate2);
    inOrder.verify(predicate1).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(false));
    inOrder.verify(predicate1).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(true));
    inOrder.verify(predicate2).resolve(eq(navigator), predicate2ViewCaptor.capture(), eq(true));
    assertThat(predicate1ViewCaptor.getAllValues())
        .extracting(NodeView::hasNext, NodeView::getPosition)
        .containsExactly(tuple(false, 1), tuple(false, 1));
    assertThat(predicate2ViewCaptor.getAllValues())
        .extracting(NodeView::hasNext, NodeView::getPosition)
        .containsExactly(tuple(false, 1));
  }

  @Test
  @DisplayName("When positional predicate is not satisfied should create node after existing ones")
  void shouldCreateNodeAfterExistingOnesWhenPositionalPredicateIsNotSatisfied() {
    // given
    when(axisResolver.resolveAxis(any(), any(), eq(true))).thenReturn(new NodeView<>(node("node")));
    when(predicate1.resolve(any(), any(), anyBoolean())).thenReturn(new NumberView<>(2.0));
    when(predicate2.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(true));

    // when
    var result = stepExpr.resolve(navigator, parentNode, true);

    // then
    assertThatIterable(result).isNotEmpty();
    verify(axisResolver).createAxisNode(navigator, parentNode, 2);
  }

  @Test
  @DisplayName(
      "When axis and predicates are partially resolvable should create new node and resolve predicates")
  void shouldCreateNodeAndResolvePredicatesWhenAxisAndPredicatesArePartiallyResolvable() {
    // given
    when(axisResolver.resolveAxis(any(), any(), eq(true))).thenReturn(new NodeView<>(node("node")));
    when(predicate1.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(true));
    when(predicate2.resolve(any(), any(), eq(true))).thenReturn(BooleanView.of(true));

    // when
    var result = stepExpr.resolve(navigator, parentNode, true);

    // then
    assertThatIterable(result).isNotEmpty();
    var inOrder = inOrder(predicate1, predicate2);
    inOrder.verify(predicate1).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(false));
    inOrder.verify(predicate2).resolve(eq(navigator), predicate2ViewCaptor.capture(), eq(false));
    inOrder.verify(predicate1).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(true));
    inOrder.verify(predicate2).resolve(eq(navigator), predicate2ViewCaptor.capture(), eq(true));
    assertThat(predicate1ViewCaptor.getAllValues())
        .extracting(NodeView::hasNext, NodeView::getPosition)
        .containsExactly(tuple(false, 1), tuple(false, 1));
    assertThat(predicate2ViewCaptor.getAllValues())
        .extracting(NodeView::hasNext, NodeView::getPosition)
        .containsExactly(tuple(false, 1), tuple(false, 1));
  }

  @Test
  @DisplayName("When unable to satisfy expression conditions should throw")
  void shouldThrowWhenUnableToSatisfyExpressionsConditions() {
    // given
    when(axisResolver.resolveAxis(any(), any(), eq(true))).thenReturn(new NodeView<>(node("node")));

    // when
    assertThatThrownBy(() -> stepExpr.resolve(navigator, parentNode, true))
        .isInstanceOf(XmlBuilderException.class);
  }

  @ParameterizedTest(name = "Given truthy predicate {0}")
  @DisplayName("Should resolve to true")
  @MethodSource("truthy")
  void shouldReturnTrueForTruthyPredicate(Expr truthy) {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));
    stepExpr = new AxisStepExpr(axisResolver, singletonList(truthy));

    // when
    var result = stepExpr.resolve(navigator, new NodeView<>(node("node")), false).toBoolean();

    // then
    assertThat(result).isTrue();
  }

  @ParameterizedTest(name = "Given falsy predicate {0}")
  @DisplayName("Should resolve to false")
  @MethodSource("falsy")
  void shouldReturnFalseForNonGreedyFalsePredicate(Expr falsy) {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));
    stepExpr = new AxisStepExpr(axisResolver, singletonList(falsy));

    // when
    var result = stepExpr.resolve(navigator, new NodeView<>(node("node")), false).toBoolean();

    // then
    assertThat(result).isFalse();
  }

  @Test
  @DisplayName("When greedy context and position is past new node should create missing nodes")
  void shouldCreateMissingNodesWhenGreedyPositionIsPastNewNode() {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node"), 1));
    stepExpr = new AxisStepExpr(axisResolver, singletonList(new NumberExpr(3.0)));

    // when
    var result = stepExpr.resolve(navigator, parentNode, true);

    // then
    assertThatIterable(result).isNotEmpty();
    var inOrder = inOrder(axisResolver);
    inOrder.verify(axisResolver).createAxisNode(navigator, parentNode, 2);
    inOrder.verify(axisResolver).createAxisNode(navigator, parentNode, 3);
    verify(axisResolver, times(2)).createAxisNode(any(), any(), anyInt());
  }

  @Test
  @DisplayName("When creating missing nodes should satisfy preceding predicates on each of them")
  void shouldSatisfyPrecedingPredicatesOnMissingNodes() {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node")));
    when(predicate1.resolve(any(), any(), anyBoolean())).thenReturn(BooleanView.of(true));
    stepExpr = new AxisStepExpr(axisResolver, asList(predicate1, new NumberExpr(3.0)));

    // when
    var result = stepExpr.resolve(navigator, parentNode, true);

    // then
    assertThatIterable(result).isNotEmpty();
    verify(predicate1, times(2)).resolve(eq(navigator), predicate1ViewCaptor.capture(), eq(true));
    assertThat(predicate1ViewCaptor.getAllValues())
        .extracting(NodeView::getPosition)
        .containsExactly(2, 3);
  }

  @ParameterizedTest(name = "position {0}")
  @MethodSource("unreachablePositions")
  @DisplayName("When position can never match should not create missing nodes")
  void shouldNotCreateMissingNodesWhenPositionCanNeverMatch(double position) {
    // given
    when(axisResolver.resolveAxis(any(), any(), anyBoolean()))
        .thenReturn(new NodeView<>(node("node"), 1));
    stepExpr = new AxisStepExpr(axisResolver, singletonList(new NumberExpr(position)));

    // when
    assertThatThrownBy(() -> stepExpr.resolve(navigator, parentNode, true).toBoolean())
        .isInstanceOf(XmlBuilderException.class);
    verify(axisResolver, never()).createAxisNode(any(), any(), anyInt());
  }

  static Stream<Arguments> unreachablePositions() {
    return Stream.of(
        arguments(2.5), arguments(Double.POSITIVE_INFINITY), arguments((double) Integer.MAX_VALUE));
  }

  @Test
  @SuppressWarnings("DirectInvocationOnMock")
  void testToString() {
    assertThat(stepExpr)
        .hasToString(axisResolver.toString() + '[' + predicate1 + "][" + predicate2 + ']');
  }
}
