package com.unified.unifiedspringboot.web.handler;

import java.util.Locale;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ApiExceptionHandlerTest.PaginationController.class)
@AutoConfigureMockMvc(addFilters = false)
@ContextConfiguration(classes = {ApiExceptionHandlerTest.PaginationController.class, ApiExceptionHandler.class})
class ApiExceptionHandlerTest {

    private static final String PAGINATION_PATH = "/test/pagination";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldUseDefaultPagination() throws Exception {
        mockMvc.perform(get(PAGINATION_PATH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageNo").value(1))
                .andExpect(jsonPath("$.pageSize").value(20));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    void shouldAcceptPageSizeBoundaries(int pageSize) throws Exception {
        mockMvc.perform(get(PAGINATION_PATH)
                        .param("pageNo", "2")
                        .param("pageSize", Integer.toString(pageSize)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pageNo").value(2))
                .andExpect(jsonPath("$.pageSize").value(pageSize));
    }

    @ParameterizedTest
    @CsvSource({
        "pageNo, 0, must be greater than or equal to 1",
        "pageSize, 0, must be greater than or equal to 1",
        "pageSize, 101, must be less than or equal to 100",
        "pageSize, abc, has an invalid value"
    })
    void shouldReturnProblemDetailForInvalidPagination(String field, String value, String message)
            throws Exception {
        mockMvc.perform(get(PAGINATION_PATH).param(field, value).locale(Locale.ENGLISH))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid request parameters"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("One or more request parameters are invalid."))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value(message));
    }

    @RestController
    static class PaginationController {

        @GetMapping(PAGINATION_PATH)
        Pagination pagination(@Valid @ModelAttribute Pagination pagination) {
            return pagination;
        }

    }

    record Pagination(@Min(1) Integer pageNo, @Min(1) @Max(100) Integer pageSize) {

        Pagination {
            pageNo = pageNo == null ? 1 : pageNo;
            pageSize = pageSize == null ? 20 : pageSize;
        }

    }

}
