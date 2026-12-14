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
import com.github.simy4.xpath.navigator.Navigator;
import com.github.simy4.xpath.navigator.Node;
import com.github.simy4.xpath.view.AbstractViewVisitor;
import com.github.simy4.xpath.view.IterableNodeView;
import com.github.simy4.xpath.view.NodeSetView;
import com.github.simy4.xpath.view.NodeView;
import com.github.simy4.xpath.view.NumberView;
import com.github.simy4.xpath.view.View;

import java.io.Serializable;
import java.util.Collection;
import java.util.Collections;
import java.util.function.Function;
import java.util.function.IntFunction;

public class AxisStepExpr implements StepExpr, Serializable {

  private static final long serialVersionUID = 1L;

  @SuppressWarnings("serial")
  private final AxisResolver axisResolver;

  @SuppressWarnings("serial")
  private final Collection<Expr> predicates;

  public AxisStepExpr(AxisResolver axisResolver) {
    this(axisResolver, Collections.emptySet());
  }

  public AxisStepExpr(AxisResolver axisResolver, Collection<Expr> predicates) {
    this.axisResolver = axisResolver;
    this.predicates = predicates;
  }

  @Override
  public final <N extends Node> IterableNodeView<N> resolve(
      Navigator<N> navigator, NodeView<N> view, boolean greedy) throws XmlBuilderException {
    final boolean newGreedy = !view.hasNext() && greedy;
    final IterableNodeView<N> result = axisResolver.resolveAxis(navigator, view, newGreedy);
    if (predicates.isEmpty()) {
      return result;
    }
    return resolvePredicates(navigator, view, result, newGreedy);
  }

  private <N extends Node> IterableNodeView<N> resolvePredicates(
      Navigator<N> navigator, NodeView<N> view, IterableNodeView<N> axis, boolean greedy)
      throws XmlBuilderException {
    IntFunction<NodeView<N>> nodeSupplier =
        position -> axisResolver.createAxisNode(navigator, view, position);
    for (Expr predicate : predicates) {
      final PredicateResolver<N> predicateResolver =
          new PredicateResolver<>(navigator, nodeSupplier, predicate, greedy);
      axis = axis.flatMap(predicateResolver);
      nodeSupplier = predicateResolver;
    }
    return axis;
  }

  @Override
  public String toString() {
    final StringBuilder stringBuilder = new StringBuilder(axisResolver.toString());
    for (Expr predicate : predicates) {
      stringBuilder.append('[').append(predicate).append(']');
    }
    return stringBuilder.toString();
  }

  private static final class PredicateResolver<T extends Node>
      implements IntFunction<NodeView<T>>, Function<NodeView<T>, IterableNodeView<T>> {

    private final Navigator<T> navigator;
    private final IntFunction<NodeView<T>> parentNodeSupplier;
    private final Expr predicate;
    private final boolean greedy;
    private boolean resolved;

    PredicateResolver(
        Navigator<T> navigator,
        IntFunction<NodeView<T>> parentNodeSupplier,
        Expr predicate,
        boolean greedy) {
      this.navigator = navigator;
      this.parentNodeSupplier = parentNodeSupplier;
      this.predicate = predicate;
      this.greedy = greedy;
    }

    @Override
    public NodeView<T> apply(int position) throws XmlBuilderException {
      final NodeView<T> newNode = parentNodeSupplier.apply(position);
      final PredicateVisitor<T> visitor = new PredicateVisitor<>(parentNodeSupplier, newNode, true);
      if (!predicate.resolve(navigator, newNode, true).visit(visitor)) {
        throw new XmlBuilderException("Unable to satisfy expression predicate: " + predicate);
      }
      return visitor.result;
    }

    @Override
    public IterableNodeView<T> apply(NodeView<T> view) {
      final IterableNodeView<T> result;
      final boolean greedy = view.isMarked() && this.greedy;
      final PredicateVisitor<T> visitor = new PredicateVisitor<>(parentNodeSupplier, view, greedy);
      if (predicate.resolve(navigator, view, greedy).visit(visitor)) {
        resolved = true;
        result = visitor.result;
      } else if (greedy) {
        throw new XmlBuilderException("Unable to satisfy expression predicate: " + predicate);
      } else if (!view.hasNext() && !resolved && this.greedy) {
        // only a positional predicate needs the new node to come after the existing ones
        result = apply(visitor.positional ? view.getPosition() + 1 : 1);
      } else {
        result = NodeSetView.empty();
      }
      return result;
    }
  }

  private static final class PredicateVisitor<T extends Node>
      extends AbstractViewVisitor<T, Boolean> {

    private final IntFunction<NodeView<T>> nodeSupplier;
    private final NodeView<T> view;
    private final boolean greedy;
    private boolean positional;
    private NodeView<T> result;

    PredicateVisitor(IntFunction<NodeView<T>> nodeSupplier, NodeView<T> view, boolean greedy) {
      this.nodeSupplier = nodeSupplier;
      this.view = view;
      this.greedy = greedy;
      this.result = view;
    }

    /**
     * Matches node position. When greedy and the position is past the given node, creates the
     * missing nodes with the same supplier, so each one satisfies preceding predicates too. The
     * last of them becomes the result.
     */
    @Override
    public Boolean visit(NumberView<T> numberView) throws XmlBuilderException {
      positional = true;
      final double number = numberView.toNumber();
      final int position = view.getPosition();
      if (0 == Double.compare(number, position)) {
        view.mark();
        return true;
      } else if (greedy
          && number > position
          && number < Integer.MAX_VALUE
          && number == Math.rint(number)) {
        for (int i = position + 1; i <= (int) number; i++) {
          result = nodeSupplier.apply(i);
        }
        return true;
      } else {
        return false;
      }
    }

    @Override
    protected Boolean returnDefault(View<T> view) {
      return view.toBoolean();
    }
  }
}
