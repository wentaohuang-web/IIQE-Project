package com.ruoyi.framework.task;

import com.ruoyi.system.service.IExamService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MockStubsPreheatTaskTest {

    @Test
    void preheatMockStubsShouldDelegateToExamService() {
        IExamService examService = mock(IExamService.class);
        MockStubsPreheatTask task = new MockStubsPreheatTask(examService);

        task.preheatMockStubs();

        verify(examService).preheatMockStubs();
    }

    @Test
    void preheatMockStubsShouldSwallowServiceException() {
        IExamService examService = mock(IExamService.class);
        doThrow(new RuntimeException("boom")).when(examService).preheatMockStubs();
        MockStubsPreheatTask task = new MockStubsPreheatTask(examService);

        assertDoesNotThrow(task::preheatMockStubs);
        verify(examService).preheatMockStubs();
    }
}