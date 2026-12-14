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

import com.github.simy4.xpath.navigator.Node;
import com.github.simy4.xpath.view.BooleanView;
import com.github.simy4.xpath.view.IterableNodeView;
import com.github.simy4.xpath.view.NumberView;
import com.github.simy4.xpath.view.View;

import java.util.Collections;

/**
 * XPath 1.0 comparison of views.
 *
 * <p>Comparison involving a node-set is true if it holds for at least one node of the set, except
 * when the other operand is a boolean: then the node-set is converted to a boolean. Comparisons
 * involving {@code NaN} are false.
 *
 * @see <a href="https://www.w3.org/TR/1999/REC-xpath-19991116/#booleans">XPath 1.0 Booleans</a>
 */
final class Comparisons {

  /** Relational operator applied to numbers. */
  interface Relation {
    boolean test(double left, double right);
  }

  /**
   * Evaluates {@code left = right}.
   *
   * @param left left view
   * @param right right view
   * @param <N> XML node type
   * @return comparison result
   */
  static <N extends Node> boolean equal(View<N> left, View<N> right) {
    return equality(left, right, false);
  }

  /**
   * Evaluates {@code left != right}.
   *
   * @param left left view
   * @param right right view
   * @param <N> XML node type
   * @return comparison result
   */
  static <N extends Node> boolean notEqual(View<N> left, View<N> right) {
    return equality(left, right, true);
  }

  /**
   * Evaluates relational {@code left op right}.
   *
   * @param left left view
   * @param right right view
   * @param relation relational operator
   * @param <N> XML node type
   * @return comparison result
   */
  static <N extends Node> boolean relate(View<N> left, View<N> right, Relation relation) {
    if (isBoolean(left) || isBoolean(right)) {
      return relation.test(booleanNumber(left), booleanNumber(right));
    }
    for (View<N> l : values(left)) {
      for (View<N> r : values(right)) {
        if (relation.test(l.toNumber(), r.toNumber())) {
          return true;
        }
      }
    }
    return false;
  }

  private static <N extends Node> boolean equality(View<N> left, View<N> right, boolean negate) {
    if (isBoolean(left) || isBoolean(right)) {
      return negate != (left.toBoolean() == right.toBoolean());
    }
    for (View<N> l : values(left)) {
      for (View<N> r : values(right)) {
        if (negate != valueEqual(l, r)) {
          return true;
        }
      }
    }
    return false;
  }

  private static <N extends Node> boolean valueEqual(View<N> left, View<N> right) {
    if (left instanceof NumberView || right instanceof NumberView) {
      return left.toNumber() == right.toNumber();
    }
    return left.toString().equals(right.toString());
  }

  private static boolean isBoolean(View<?> view) {
    return view instanceof BooleanView;
  }

  /** Number of a view compared to a boolean: node-sets are converted to booleans first. */
  private static double booleanNumber(View<?> view) {
    if (view instanceof IterableNodeView) {
      return view.toBoolean() ? 1.0 : 0.0;
    }
    return view.toNumber();
  }

  /** Values to compare: every node of a node-set, or the view itself. */
  private static <N extends Node> Iterable<? extends View<N>> values(View<N> view) {
    return view instanceof IterableNodeView
        ? (IterableNodeView<N>) view
        : Collections.singletonList(view);
  }

  private Comparisons() {}
}
