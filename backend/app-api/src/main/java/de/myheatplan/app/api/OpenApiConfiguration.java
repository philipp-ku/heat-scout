package de.myheatplan.app.api;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Metadata of the generated OpenAPI document (ADR-0013). The server is fixed to {@code /}, so the committed {@code
 * api/openapi.json} does not depend on the host and port of the run that generated it.
 */
@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI myHeatPlanOpenApi() {
        return new OpenAPI()
                .info(new Info().title("MyHeatPlan API").version("v1"))
                .servers(List.of(new Server().url("/")));
    }
}
