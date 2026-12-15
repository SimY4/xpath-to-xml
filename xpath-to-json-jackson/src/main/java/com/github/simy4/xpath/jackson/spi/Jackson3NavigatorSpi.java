/*
 * Copyright 2018-2021 Alex Simkin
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
package com.github.simy4.xpath.jackson.spi;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.jackson.navigator.Jackson3Navigator;
import com.github.simy4.xpath.jackson.navigator.Jackson3Node;
import com.github.simy4.xpath.navigator.Navigator;
import com.github.simy4.xpath.spi.Effect;
import com.github.simy4.xpath.spi.NavigatorSpi;
import tools.jackson.databind.JsonNode;

/**
 * Jackson 3 model navigator extension SPI.
 *
 * <p>This module supports Jackson 2 and Jackson 3, and users bring either of them. This SPI is
 * loaded together with every other one, so it must not fail when Jackson 3 is missing or the
 * runtime is older than Java 17: it handles no values then.
 */
public class Jackson3NavigatorSpi implements NavigatorSpi {

  private static final boolean JACKSON_PRESENT = isJacksonPresent();

  @Override
  public boolean canHandle(Object o) {
    return JACKSON_PRESENT && o instanceof JsonNode;
  }

  @Override
  @SuppressWarnings("unchecked")
  public <T> T process(T json, Iterable<Effect> effects) throws XmlBuilderException {
    if (!canHandle(json)) {
      throw new IllegalArgumentException("JSON model is not supported");
    }
    final Jackson3Node root = Jackson3Node.root((JsonNode) json);
    final Navigator<Jackson3Node> navigator = new Jackson3Navigator(root);
    for (Effect effect : effects) {
      effect.perform(navigator, root);
    }
    return (T) root.get();
  }

  private static boolean isJacksonPresent() {
    try {
      Class.forName(
          "tools.jackson.databind.JsonNode", false, Jackson3NavigatorSpi.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException | LinkageError e) {
      return false;
    }
  }
}
