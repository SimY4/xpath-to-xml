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
package com.github.simy4.xpath.json.spi;

import com.github.simy4.xpath.XmlBuilderException;
import com.github.simy4.xpath.json.navigator.JakartaJsonNavigator;
import com.github.simy4.xpath.json.navigator.JakartaJsonNode;
import com.github.simy4.xpath.navigator.Navigator;
import com.github.simy4.xpath.spi.Effect;
import com.github.simy4.xpath.spi.NavigatorSpi;
import jakarta.json.JsonValue;
import jakarta.json.spi.JsonProvider;

/**
 * Jakarta JSON model navigator extension SPI.
 *
 * <p>Jakarta JSON API and its implementation are optional at runtime. This SPI is loaded together
 * with every other one, so it must not fail when they are missing: it handles no values without the
 * API and looks the JSON provider up on first use.
 */
public class JakartaJsonNavigatorSpi implements NavigatorSpi {

  private static final boolean JSON_API_PRESENT = isJsonApiPresent();

  private volatile JsonProvider jsonProvider;

  @Override
  public boolean canHandle(Object o) {
    return JSON_API_PRESENT && o instanceof JsonValue;
  }

  @Override
  @SuppressWarnings("unchecked")
  public <T> T process(T json, Iterable<Effect> effects) throws XmlBuilderException {
    if (!canHandle(json)) {
      throw new IllegalArgumentException("JSON model is not supported");
    }
    final JakartaJsonNode root = JakartaJsonNode.root((JsonValue) json);
    final JsonProvider jsonProvider = jsonProvider();
    final Navigator<JakartaJsonNode> navigator = new JakartaJsonNavigator(jsonProvider, root);
    for (Effect effect : effects) {
      effect.perform(navigator, root);
    }
    return (T) root.toJson(jsonProvider);
  }

  private JsonProvider jsonProvider() {
    JsonProvider provider = jsonProvider;
    if (null == provider) {
      synchronized (this) {
        provider = jsonProvider;
        if (null == provider) {
          provider = JsonProvider.provider();
          jsonProvider = provider;
        }
      }
    }
    return provider;
  }

  private static boolean isJsonApiPresent() {
    try {
      Class.forName(
          "jakarta.json.JsonValue", false, JakartaJsonNavigatorSpi.class.getClassLoader());
      return true;
    } catch (ClassNotFoundException | LinkageError e) {
      return false;
    }
  }
}
