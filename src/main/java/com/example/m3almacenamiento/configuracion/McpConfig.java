package com.example.m3almacenamiento.configuracion;

import org.springframework.ai.mcp.customizer.McpStatelessSyncServerCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.PropertySource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@PropertySource(value = "classpath:mcp.properties", encoding = "UTF-8")
public class McpConfig {

    /** Le manda a Claude, al conectarse, el contenido de resources/mcp/instrucciones.md. */
    @Bean
    public McpStatelessSyncServerCustomizer instruccionesMcp(
            @Value("classpath:mcp/instrucciones.md") Resource archivo) throws IOException {
        String instrucciones = archivo.getContentAsString(StandardCharsets.UTF_8);
        return servidor -> servidor.instructions(instrucciones);
    }
}
