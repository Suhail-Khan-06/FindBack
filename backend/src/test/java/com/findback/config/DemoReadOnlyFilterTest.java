package com.findback.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class DemoReadOnlyFilterTest {

    private static DemoReadOnlyFilter filter(boolean readOnly) {
        return new DemoReadOnlyFilter(new FindBackProperties("Asia/Kolkata", null,
                new FindBackProperties.Demo(true, readOnly), null, null, null));
    }

    private static MockHttpServletResponse run(DemoReadOnlyFilter filter, String method, String uri) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, uri);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    @ParameterizedTest
    @CsvSource({"POST,/api/reports/lost", "PUT,/api/reports/1", "POST,/api/claims/3/approve",
            "POST,/api/auth/register", "DELETE,/api/reports/1/photo", "POST,/api/admin/users/2/suspend"})
    void readOnlyDemoRejectsEveryWrite(String method, String uri) throws Exception {
        MockHttpServletResponse response = run(filter(true), method, uri);
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("DEMO_READ_ONLY");
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/reports", "GET,/api/claims/3", "POST,/api/auth/login", "POST,/api/auth/logout",
            "GET,/browse"})
    void readOnlyDemoStillAllowsBrowsingAndSigningIn(String method, String uri) throws Exception {
        assertThat(run(filter(true), method, uri).getStatus()).isEqualTo(200);
    }

    @Test
    void normalDeploymentsAreUnaffected() throws Exception {
        assertThat(run(filter(false), "POST", "/api/reports/lost").getStatus()).isEqualTo(200);
    }
}
