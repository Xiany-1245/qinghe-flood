package com.qinghe.server.config;

import com.qinghe.server.client.ModelClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class ModelClientConfig {
    // 使用独立服务令牌调用模型接口。
    @Bean
    ModelClient modelClient(RestClient.Builder builder, @Value("${qinghe.model.base-url}") String url,
                            @Value("${qinghe.model.token}") String token) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));

        var client = builder.baseUrl(url).requestFactory(factory)
                .defaultHeaders(headers -> headers.setBearerAuth(token)).build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(client))
                .build().createClient(ModelClient.class);
    }
}
