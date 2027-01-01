package com.zincoid.nullbot.api.ai.tool;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 工具定义：名称、描述与 JSON Schema 参数。
 * <p>Tool definition: name, description, and JSON Schema parameters.</p>
 *
 * @param name        the tool name
 * @param description the tool description
 * @param parameters  the JSON Schema parameters
 */
public record ToolDefinition(String name, String description, ObjectNode parameters) {

    /**
     * 为工具创建参数定义。
     * <p>Starts a JSON schema for the tool.</p>
     *
     * @param name        the tool name
     * @param description the description shown to the model
     * @return a new builder
     */
    public static Builder builder(String name, String description) {
        return new Builder(name, description);
    }

    /**
     * 构建工具参数的 JSON Schema，未指定为必填的参数均可省略。
     * <p>Builds a JSON schema with optional parameters by default.</p>
     */
    public static class Builder {

        private final String name;
        private final String description;
        private final List<ParamSpec> params = new ArrayList<>();
        private final Set<String> required = new LinkedHashSet<>();

        /**
         * 指定工具名和用途。
         * <p>Sets the tool name and description.</p>
         *
         * @param name        the tool name
         * @param description the description shown to the model
         */
        public Builder(String name, String description) {
            this.name = name;
            this.description = description;
        }

        /**
         * 声明可选字符串参数。
         * <p>Declares an optional string parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @return this builder
         */
        public Builder addString(String name, String description) {
            return addString(name, description, false);
        }

        /**
         * 声明字符串参数。
         * <p>Declares a string parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @param required    whether the property is required
         * @return this builder
         */
        public Builder addString(String name, String description, boolean required) {
            params.add(new ParamSpec(name, "string", description, null));
            if (required) {
                this.required.add(name);
            }
            return this;
        }

        /**
         * 声明可选整数参数。
         * <p>Declares an optional integer parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @return this builder
         */
        public Builder addInteger(String name, String description) {
            return addInteger(name, description, false);
        }

        /**
         * 声明整数参数。
         * <p>Declares an integer parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @param required    whether the property is required
         * @return this builder
         */
        public Builder addInteger(String name, String description, boolean required) {
            params.add(new ParamSpec(name, "integer", description, null));
            if (required) {
                this.required.add(name);
            }
            return this;
        }

        /**
         * 声明可选布尔参数。
         * <p>Declares an optional boolean parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @return this builder
         */
        public Builder addBoolean(String name, String description) {
            return addBoolean(name, description, false);
        }

        /**
         * 声明布尔参数。
         * <p>Declares a boolean parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @param required    whether the property is required
         * @return this builder
         */
        public Builder addBoolean(String name, String description, boolean required) {
            params.add(new ParamSpec(name, "boolean", description, null));
            if (required) {
                this.required.add(name);
            }
            return this;
        }

        /**
         * 声明可选枚举参数。
         * <p>Declares an optional enumerated string parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @param values      the allowed strings, sorted in the generated schema
         * @return this builder
         */
        public Builder addEnum(String name, String description, Set<String> values) {
            return addEnum(name, description, values, false);
        }

        /**
         * 声明枚举参数。
         * <p>Declares an enumerated string parameter.</p>
         *
         * @param name        the property name
         * @param description the description shown to the model
         * @param values      the allowed strings, sorted in the generated schema
         * @param required    whether the property is required
         * @return this builder
         */
        public Builder addEnum(String name, String description, Set<String> values, boolean required) {
            params.add(new ParamSpec(name, "string", description, new TreeSet<>(values)));
            if (required) {
                this.required.add(name);
            }
            return this;
        }

        /**
         * 构建工具定义。
         * <p>Builds the tool definition.</p>
         *
         * @return the tool definition
         */
        public ToolDefinition build() {
            ObjectNode root = JsonNodeFactory.instance.objectNode();
            root.put("type", "object");
            ObjectNode properties = root.putObject("properties");
            for (ParamSpec spec : params) {
                ObjectNode property = properties.putObject(spec.name);
                property.put("type", spec.type);
                property.put("description", spec.description);
                if (spec.enumValues != null) {
                    ArrayNode choices = property.putArray("enum");
                    spec.enumValues.forEach(choices::add);
                }
            }
            if (!required.isEmpty()) {
                ArrayNode requiredNames = root.putArray("required");
                required.forEach(requiredNames::add);
            }
            return new ToolDefinition(name, description, root);
        }
    }

    private record ParamSpec(String name, String type, String description, Set<String> enumValues) {
    }
}
