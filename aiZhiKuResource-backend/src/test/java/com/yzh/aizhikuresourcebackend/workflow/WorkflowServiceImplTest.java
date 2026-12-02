package com.yzh.aizhikuresourcebackend.workflow;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition;
import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowInstance;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowInstanceStatusEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.ResourceRouter;
import com.yzh.aizhikuresourcebackend.mapper.WorkflowInstanceMapper;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WorkflowDefinitionService;
import com.yzh.aizhikuresourcebackend.service.workflow.WorkflowServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 工作流启动唯一键冲突兜底分支测试。
 */
class WorkflowServiceImplTest {

    private WorkflowDefinitionService definitionService;
    private WorkflowInstanceMapper instanceMapper;
    private ApplicationEventPublisher eventPublisher;
    private UserService userService;
    private ResourceRouter resourceRouter;
    private WorkflowServiceImpl workflowService;

    @BeforeEach
    void setUp() {
        definitionService = mock(WorkflowDefinitionService.class);
        instanceMapper = mock(WorkflowInstanceMapper.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        userService = mock(UserService.class);
        resourceRouter = mock(ResourceRouter.class);

        workflowService = new WorkflowServiceImpl();
        ReflectionTestUtils.setField(workflowService, "definitionService", definitionService);
        ReflectionTestUtils.setField(workflowService, "instanceMapper", instanceMapper);
        ReflectionTestUtils.setField(workflowService, "eventPublisher", eventPublisher);
        ReflectionTestUtils.setField(workflowService, "userService", userService);
        ReflectionTestUtils.setField(workflowService, "resourceRouter", resourceRouter);

        when(resourceRouter.isResourceValid("picture", 1001L)).thenReturn(true);
        User applicant = new User();
        applicant.setId(42L);
        when(userService.getOne(any(Wrapper.class))).thenReturn(applicant);
        when(definitionService.resolveWorkflowTypeBySpace(null)).thenReturn("public_review");
        WorkflowDefinition definition = new WorkflowDefinition();
        definition.setId(9L);
        when(definitionService.getByType("public_review")).thenReturn(definition);
    }

    @Test
    void startAudit_duplicateKey_usesCurrentReadAndReusesExistingPendingInstance() {
        WorkflowInstance existing = new WorkflowInstance();
        existing.setId(777L);
        existing.setBizType("picture");
        existing.setBizId(1001L);
        existing.setStatus(WorkFlowInstanceStatusEnum.PENDING.getValue());

        when(instanceMapper.insert(any(WorkflowInstance.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'picture-1001' for key 'uk_biz_pending'"));
        when(instanceMapper.selectPendingByKeyForShare("picture-1001")).thenReturn(existing);

        WorkflowInstance result = workflowService.startAudit("picture", 1001L, 42L, null, "private");

        assertSame(existing, result);
        verify(instanceMapper).selectPendingByKeyForShare("picture-1001");
        verify(instanceMapper, never()).selectOne(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void startAudit_duplicateKey_whenPendingAlreadyEnded_throwsOperationErrorInsteadOfNpe() {
        when(instanceMapper.insert(any(WorkflowInstance.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'picture-1001' for key 'uk_biz_pending'"));
        when(instanceMapper.selectPendingByKeyForShare("picture-1001")).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> workflowService.startAudit("picture", 1001L, 42L, null, "private"));

        assertEquals(ErrorCode.OPERATION_ERROR.getCode(), ex.getCode());
        verify(instanceMapper).selectPendingByKeyForShare("picture-1001");
        verifyNoInteractions(eventPublisher);
    }
}
