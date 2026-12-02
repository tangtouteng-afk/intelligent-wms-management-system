package com.wms.config;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import org.springframework.boot.autoconfigure.data.redis.LettuceClientConfigurationBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Lettuce 快速失败配置：当本地开发环境未启动 Redis 时，150ms 内快速失败并直接拒绝离线排队命令，
 * 彻底消除 Windows 下连接未监听端口产生 2s+ TCP SYN 重传阻塞。
 */
@Configuration
public class RedisFastFailConfig {

    @Bean
    public LettuceClientConfigurationBuilderCustomizer lettuceFastFailCustomizer() {
        return builder -> {
            SocketOptions socketOptions = SocketOptions.builder()
                    .connectTimeout(Duration.ofMillis(150))
                    .build();
            ClientOptions clientOptions = ClientOptions.builder()
                    .socketOptions(socketOptions)
                    .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                    .autoReconnect(true)
                    .build();
            builder.commandTimeout(Duration.ofMillis(250))
                    .shutdownTimeout(Duration.ZERO)
                    .clientOptions(clientOptions);
        };
    }
}
