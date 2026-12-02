package com.wms.face;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 按 face.engine.mode 装配算法实现；切换实现不需要改动任何业务代码。
 *
 * <p>保持 Java 8 语法：本项目 maven-compiler-plugin 实际以 -source 8 编译
 * （spring-boot-dependencies 的默认设置），因此不使用 switch 表达式等新语法。</p>
 */
@Configuration
public class FaceEngineConfiguration {

    @Bean
    public FaceEngine faceEngine(FaceProperties props) {
        String mode = props.getMode() == null ? "mock" : props.getMode().toLowerCase();
        if ("http".equals(mode)) {
            return new HttpFaceEngine(props);
        }
        if ("local".equals(mode)) {
            // ONNX Runtime Java 在 Spring Boot 进程内加载权重；模型缺失时引擎内部自动降级
            return new LocalOnnxFaceEngine(props);
        }
        return new MockFaceEngine();
    }
}
