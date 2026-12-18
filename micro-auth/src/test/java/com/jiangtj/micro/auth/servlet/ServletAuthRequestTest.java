package com.jiangtj.micro.auth.servlet;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.*;

class ServletAuthRequestTest {

    @Test
    void getSessionAttributeShouldNotCreateSession() {
        MockHttpServletRequest rawRequest = new MockHttpServletRequest();
        ServletAuthRequest request = new ServletAuthRequest(rawRequest);

        assertNull(request.getSessionAttribute("user"));
        assertNull(rawRequest.getSession(false));
    }

    @Test
    void getSessionAttributeShouldReadExistingSession() {
        MockHttpServletRequest rawRequest = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("user", "admin");
        rawRequest.setSession(session);
        ServletAuthRequest request = new ServletAuthRequest(rawRequest);

        assertEquals("admin", request.getSessionAttribute("user"));
        assertNull(request.getSessionAttribute("nonexistent"));
    }
}
