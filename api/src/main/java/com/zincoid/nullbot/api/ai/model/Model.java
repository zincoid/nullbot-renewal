package com.zincoid.nullbot.api.ai.model;

/**
 * 模型调用端口。
 * <p>Model invocation port.
 */
public interface Model {

    /**
     * 调用模型并返回结果。
     * <p>Invokes the model and returns the result.
     *
     * @param request the model request
     * @return the model response
     */
    ModelResponse invoke(ModelRequest request);
}
