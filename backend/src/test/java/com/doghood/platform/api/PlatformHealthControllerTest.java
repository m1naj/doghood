package com.doghood.platform.api;

import com.doghood.identity.security.ApiAccessDeniedHandler;
import com.doghood.identity.security.ApiAuthenticationEntryPoint;
import com.doghood.identity.security.BearerAuthenticationFilter;
import com.doghood.identity.security.SecurityConfig;
import com.doghood.platform.ratelimit.PublicReadRateLimitInterceptor;
import com.doghood.platform.ratelimit.RateLimitWebConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = PlatformHealthController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {
                        SecurityConfig.class,
                        BearerAuthenticationFilter.class,
                        ApiAuthenticationEntryPoint.class,
                        ApiAccessDeniedHandler.class,
                        PublicReadRateLimitInterceptor.class,
                        RateLimitWebConfig.class
                }
        )
)
class PlatformHealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void healthReturnsOkWithoutExposingDomainData() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.service").value("doghood"))
                .andExpect(jsonPath("$.details").doesNotExist());
    }
}
