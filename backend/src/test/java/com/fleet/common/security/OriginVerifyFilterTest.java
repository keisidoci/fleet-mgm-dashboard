package com.fleet.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class OriginVerifyFilterTest {

    private final OriginVerifyFilter filter = new OriginVerifyFilter("s3cret");

    @Test
    void letsApiRequestsWithTheSecretThrough() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/vehicles");
        request.addHeader(OriginVerifyFilter.HEADER, "s3cret");
        var chain = new MockFilterChain();

        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void rejectsApiRequestsWithoutTheSecret() throws Exception {
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/vehicles"), response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void rejectsAWrongSecret() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/vehicles");
        request.addHeader(OriginVerifyFilter.HEADER, "guess");
        var response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void doesNotGuardTheHealthEndpoint() throws Exception {
        var chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
