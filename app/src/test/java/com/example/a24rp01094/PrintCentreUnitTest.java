package com.example.a24rp01094;

import com.example.a24rp01094.config.ApiConfig;
import com.example.a24rp01094.model.PrintJob;
import com.example.a24rp01094.session.SessionManager;
import com.example.a24rp01094.ui.UiHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Unit tests verifying PrintJob lifecycle helpers, role constants, and hosted API URL constraints.
 */
public class PrintCentreUnitTest {

    @Test
    public void apiBaseUrlHasValidSchemeAndTrailingSlash() {
        String lower = ApiConfig.BASE_URL.toLowerCase();
        assertTrue(lower.startsWith("http://") || lower.startsWith("https://"));
        assertTrue(lower.endsWith("/"));
    }

    @Test
    public void printJobStatusAndModeLabelsMatchSpecification() {
        PrintJob job = new PrintJob();
        job.requestId = 7;
        job.pageCount = 4;
        job.copies = 3;
        job.totalSheets = 12;
        job.printMode = "colour";
        job.status = "in_progress";
        job.displayStatus = "in_progress";
        job.isCancelled = false;

        assertEquals("Colour", job.getPrintModeLabel());
        assertEquals("In Progress", job.getStatusLabel());
        assertTrue(job.isInProgress());
        assertFalse(job.isPending());
        assertFalse(job.isReady());

        job.isCancelled = true;
        job.displayStatus = "cancelled";
        assertEquals("Cancelled", job.getStatusLabel());
        assertFalse(job.isInProgress());
    }

    @Test
    public void roleConstantsMatchDatabaseEnum() {
        assertEquals("staff_requester", SessionManager.ROLE_REQUESTER);
        assertEquals("print_operator", SessionManager.ROLE_OPERATOR);
    }

    @Test
    public void passwordValidationRequiresSpecialCharacter() {
        assertTrue(UiHelper.isValidPassword("Req2026!"));
        assertTrue(UiHelper.isValidPassword("Abc123@5"));          // 8 chars
        assertTrue(UiHelper.isValidPassword("Abc123456789!123"));  // 16 chars
        assertFalse(UiHelper.isValidPassword("Req2026Pass"));      // no special character
        assertFalse(UiHelper.isValidPassword("Abc1234"));          // 7 chars
        assertFalse(UiHelper.isValidPassword("Abc12345678901234")); // 17 chars
        assertFalse(UiHelper.isValidPassword("Pass 1234"));        // space
    }
}
