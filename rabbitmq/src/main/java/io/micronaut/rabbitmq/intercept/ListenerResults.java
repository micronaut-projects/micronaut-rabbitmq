/*
 * Copyright 2017-2020 original authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.micronaut.rabbitmq.intercept;

import io.micronaut.core.type.Argument;
import io.micronaut.core.type.ReturnType;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * The results of listener methods, which an asynchronous one returns as a {@link CompletionStage}.
 */
final class ListenerResults {

    private ListenerResults() {
    }

    /**
     * @param returnType The return type of a listener
     * @return The type of its result, which for an asynchronous one is what the stage completes with, or {@code null}
     * if the return type doesn't tell
     */
    static @Nullable Argument<?> resultType(ReturnType<?> returnType) {
        return returnType.isAsync() ? completesWith(returnType) : returnType.asArgument();
    }

    /**
     * @param returnType The return type of an asynchronous method
     * @return What its stage completes with, or {@code null} if the type doesn't tell. A subtype of
     * {@link CompletionStage} can have type variables of its own, so what it says of the one of the stage is followed.
     */
    private static @Nullable Argument<?> completesWith(ReturnType<?> returnType) {
        Class<?> type = returnType.getType();
        Map<String, Argument<?>> variables = returnType.getTypeVariables();
        while (type != CompletableFuture.class && type != CompletionStage.class) {
            Type stage = stageSupertype(type);
            if (stage instanceof Class<?> plain) {
                // it has no type variables, and extends one that has
                type = plain;
                variables = Map.of();
                continue;
            }
            if (!(stage instanceof ParameterizedType supertype)) {
                return null;
            }
            type = (Class<?>) supertype.getRawType();
            Type[] arguments = supertype.getActualTypeArguments();
            Map<String, Argument<?>> declared = new HashMap<>();
            for (int i = 0; i < arguments.length; i++) {
                Argument<?> argument = null;
                if (arguments[i] instanceof Class<?> known) {
                    argument = Argument.of(known);
                } else if (arguments[i] instanceof TypeVariable<?> variable) {
                    argument = variables.get(variable.getName());
                }
                if (argument != null) {
                    declared.put(type.getTypeParameters()[i].getName(), argument);
                }
            }
            variables = declared;
        }
        return variables.get("T");
    }

    private static @Nullable Type stageSupertype(Class<?> type) {
        Class<?> superclass = type.getSuperclass();
        if (superclass != null && CompletionStage.class.isAssignableFrom(superclass)) {
            return type.getGenericSuperclass();
        }
        for (Type implemented : type.getGenericInterfaces()) {
            Type raw = implemented instanceof ParameterizedType parameterized ? parameterized.getRawType() : implemented;
            if (raw instanceof Class<?> known && CompletionStage.class.isAssignableFrom(known)) {
                return implemented;
            }
        }
        return null;
    }
}
