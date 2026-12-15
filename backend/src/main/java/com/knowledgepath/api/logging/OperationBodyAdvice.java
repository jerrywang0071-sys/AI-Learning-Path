package com.knowledgepath.api.logging;

import com.knowledgepath.api.common.ApiResponse;
import java.lang.reflect.Type;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/** Observe decoded DTOs without buffering request streams, uploads or response bytes. */
@RestControllerAdvice
public class OperationBodyAdvice extends RequestBodyAdviceAdapter implements ResponseBodyAdvice<Object> {
  @Override
  public boolean supports(MethodParameter parameter, Type type, Class<? extends HttpMessageConverter<?>> converter) {
    return OperationAudit.current() != null;
  }

  @Override
  public Object afterBodyRead(Object body, HttpInputMessage input, MethodParameter parameter,
      Type type, Class<? extends HttpMessageConverter<?>> converter) {
    OperationAudit.Call call = OperationAudit.current();
    if (call != null) {
      Object route = RequestContextHolder.currentRequestAttributes().getAttribute(
          HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
      call.input(body, String.valueOf(route));
    }
    return body;
  }

  @Override
  public boolean supports(MethodParameter type, Class<? extends HttpMessageConverter<?>> converter) {
    return OperationAudit.current() != null;
  }

  @Override
  public Object beforeBodyWrite(Object body, MethodParameter type, MediaType mediaType,
      Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
    OperationAudit.Call call = OperationAudit.current();
    if (call != null && body instanceof ApiResponse<?> api && request instanceof ServletServerHttpRequest http) {
      call.output(http.getServletRequest(), api);
    }
    return body;
  }
}
