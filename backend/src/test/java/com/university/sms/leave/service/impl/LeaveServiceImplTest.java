package com.university.sms.leave.service.impl;

import com.university.sms.common.exception.BusinessException;
import com.university.sms.leave.dto.LeaveApprovalDTO;
import com.university.sms.leave.dto.LeaveRequestDTO;
import com.university.sms.leave.entity.LeaveApproval;
import com.university.sms.leave.entity.LeaveRequest;
import com.university.sms.leave.mapper.LeaveApprovalMapper;
import com.university.sms.leave.mapper.LeaveRequestMapper;
import com.university.sms.student.entity.Student;
import com.university.sms.student.mapper.StudentMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("LeaveServiceImpl 单元测试")
class LeaveServiceImplTest {

    @Mock
    private LeaveRequestMapper leaveRequestMapper;
    @Mock
    private LeaveApprovalMapper approvalMapper;
    @Mock
    private StudentMapper studentMapper;

    @InjectMocks
    private LeaveServiceImpl leaveService;

    private Student testStudent;
    private LeaveRequest pendingLeave;
    private LeaveRequest approvedLeave;

    @BeforeEach
    void setUp() {
        testStudent = new Student();
        testStudent.setId(1L);
        testStudent.setStudentNo("2024001");
        testStudent.setName("张三");
        testStudent.setDepartment("计算机学院");
        testStudent.setClassNo("软工2401");

        pendingLeave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(2), BigDecimal.valueOf(3), LeaveRequest.STATUS_PENDING);
        approvedLeave = createLeaveRequest(2L, 1L, LocalDate.now(), LocalDate.now().plusDays(2), BigDecimal.valueOf(3), LeaveRequest.STATUS_APPROVED);
    }

    // ===== 提交请假测试 =====

    @Nested
    @DisplayName("submitLeave - 提交请假申请")
    class SubmitLeaveTests {

        @Test
        @DisplayName("结束日期早于开始日期时抛出异常")
        void shouldThrowException_whenEndDateBeforeStartDate() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2024, 6, 10));
            dto.setEndDate(LocalDate.of(2024, 6, 5));
            dto.setReason("生病");

            assertThatThrownBy(() -> leaveService.submitLeave(1L, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessage("结束日期不能早于开始日期");
        }

        @Test
        @DisplayName("单日请假时长计算正确")
        void shouldCalculateSingleDayLeaveCorrectly() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2024, 6, 10));
            dto.setEndDate(LocalDate.of(2024, 6, 10));
            dto.setReason("生病");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                leave.getDuration().compareTo(BigDecimal.ONE) == 0
            ));
        }

        @Test
        @DisplayName("多日请假时长计算正确")
        void shouldCalculateMultiDayLeaveCorrectly() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2024, 6, 10));
            dto.setEndDate(LocalDate.of(2024, 6, 12));
            dto.setReason("生病");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                leave.getDuration().compareTo(new BigDecimal("3")) == 0
            ));
        }

        @Test
        @DisplayName("提交成功后状态为 PENDING")
        void shouldSetStatusToPending_whenSubmitSuccessfully() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_PERSONAL);
            dto.setStartDate(LocalDate.of(2024, 6, 10));
            dto.setEndDate(LocalDate.of(2024, 6, 11));
            dto.setReason("有事");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                LeaveRequest.STATUS_PENDING.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("紧急请假标记正确保存")
        void shouldSaveUrgentFlagCorrectly() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2024, 6, 10));
            dto.setEndDate(LocalDate.of(2024, 6, 11));
            dto.setReason("紧急就医");
            dto.setUrgent(true);

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                Boolean.TRUE.equals(leave.getUrgent())
            ));
        }
    }

    // ===== 审批流程测试 =====

    @Nested
    @DisplayName("approveLeave - 请假审批流程")
    class ApproveLeaveTests {

        @Test
        @DisplayName("请假记录不存在时抛出异常")
        void shouldThrowException_whenLeaveNotFound() {
            when(leaveRequestMapper.selectById(999L)).thenReturn(null);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            assertThatThrownBy(() -> leaveService.approveLeave(999L, dto, 1L, "李老师", "COUNSELOR"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("拒绝时状态直接变为 REJECTED")
        void shouldSetStatusToRejected_whenRejected() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("理由不充分");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                LeaveRequest.STATUS_REJECTED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("辅导员批准 - 2天请假直接通过")
        void shouldDirectlyApprove_whenCounselorApproves2Days() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(1), BigDecimal.valueOf(2), LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_APPROVED.equals(l.getStatus())
            ));
        }

        @Test
        @DisplayName("辅导员批准 - 3天请假直接通过（边界值）")
        void shouldDirectlyApprove_whenCounselorApproves3Days() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(2), BigDecimal.valueOf(3), LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_APPROVED.equals(l.getStatus())
            ));
        }

        @Test
        @DisplayName("辅导员批准 - 4天请假需转院系领导审批（超过阈值）")
        void shouldEscalateToDepartmentHead_whenCounselorApproves4Days() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(3), BigDecimal.valueOf(4), LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("情况属实，需院系领导审批");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_COUNSELOR_APPROVED.equals(l.getStatus())
            ));
        }

        @Test
        @DisplayName("院系领导批准 - 状态变为 APPROVED")
        void shouldSetStatusToApproved_whenDepartmentHeadApproves() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(3), BigDecimal.valueOf(4), LeaveRequest.STATUS_COUNSELOR_APPROVED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 2L, "王院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_APPROVED.equals(l.getStatus())
            ));
        }

        @Test
        @DisplayName("审批记录应正确保存")
        void shouldSaveApprovalRecordCorrectly() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意请假");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(approvalMapper).insert(argThat(approval ->
                approval.getLeaveRequestId().equals(1L) &&
                approval.getApproverId().equals(1L) &&
                approval.getApproverName().equals("李老师") &&
                approval.getApproverRole().equals("COUNSELOR") &&
                "APPROVE".equals(approval.getAction()) &&
                "同意请假".equals(approval.getComment())
            ));
        }

        @Test
        @DisplayName("拒绝的审批记录动作应为 REJECT")
        void shouldSaveRejectActionCorrectly() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("理由不充分");

            leaveService.approveLeave(1L, dto, 1L, "李老师", "COUNSELOR");

            verify(approvalMapper).insert(argThat(approval ->
                "REJECT".equals(approval.getAction())
            ));
        }

        @Test
        @DisplayName("院系领导拒绝后状态变为 REJECTED")
        void shouldSetStatusToRejected_whenDepartmentHeadRejects() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(3), BigDecimal.valueOf(4), LeaveRequest.STATUS_COUNSELOR_APPROVED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("请假时间过长，不予批准");

            leaveService.approveLeave(1L, dto, 2L, "王院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_REJECTED.equals(l.getStatus())
            ));
        }

        @Test
        @DisplayName("完整审批链路：PENDING -> COUNSELOR_APPROVED -> APPROVED")
        void shouldCompleteApprovalChainCorrectly() {
            LeaveRequest leave = createLeaveRequest(1L, 1L, LocalDate.now(), LocalDate.now().plusDays(3), BigDecimal.valueOf(4), LeaveRequest.STATUS_PENDING);
            
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);
            
            LeaveApprovalDTO counselorApprove = new LeaveApprovalDTO();
            counselorApprove.setApproved(true);
            counselorApprove.setComment("情况属实，需院系领导审批");
            
            leaveService.approveLeave(1L, counselorApprove, 1L, "李老师", "COUNSELOR");
            
            verify(leaveRequestMapper).updateById(argThat(l ->
                LeaveRequest.STATUS_COUNSELOR_APPROVED.equals(l.getStatus())
            ));
            
            leave.setStatus(LeaveRequest.STATUS_COUNSELOR_APPROVED);
            
            LeaveApprovalDTO deptHeadApprove = new LeaveApprovalDTO();
            deptHeadApprove.setApproved(true);
            deptHeadApprove.setComment("同意");
            
            leaveService.approveLeave(1L, deptHeadApprove, 2L, "王院长", "DEPARTMENT_HEAD");
            
            verify(leaveRequestMapper, times(2)).updateById(argThat(l ->
                LeaveRequest.STATUS_APPROVED.equals(l.getStatus())
            ));
        }
    }

    // ===== 销假测试 =====

    @Nested
    @DisplayName("registerReturn - 销假登记")
    class RegisterReturnTests {

        @Test
        @DisplayName("请假记录不存在时抛出异常")
        void shouldThrowException_whenLeaveNotFound() {
            when(leaveRequestMapper.selectById(999L)).thenReturn(null);

            assertThatThrownBy(() -> leaveService.registerReturn(999L, LocalDate.now()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("非已批准状态的请假不能销假")
        void shouldThrowException_whenLeaveNotApproved() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.now()))
                .isInstanceOf(BusinessException.class)
                .hasMessage("只有已批准的请假才能销假");
        }

        @Test
        @DisplayName("已批准请假销假后状态变为 COMPLETED")
        void shouldSetStatusToCompleted_whenRegisterReturn() {
            when(leaveRequestMapper.selectById(2L)).thenReturn(approvedLeave);

            LocalDate returnDate = LocalDate.of(2024, 6, 13);
            leaveService.registerReturn(2L, returnDate);

            verify(leaveRequestMapper).updateById(argThat(leave ->
                LeaveRequest.STATUS_COMPLETED.equals(leave.getStatus()) &&
                returnDate.equals(leave.getReturnDate())
            ));
        }
    }

    // ===== 查询测试 =====

    @Nested
    @DisplayName("getLeaveById - 查询请假详情")
    class GetLeaveByIdTests {

        @Test
        @DisplayName("请假记录不存在时抛出异常")
        void shouldThrowException_whenLeaveNotFound() {
            when(leaveRequestMapper.selectById(999L)).thenReturn(null);

            assertThatThrownBy(() -> leaveService.getLeaveById(999L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("请假记录不存在");
        }
    }

    // ===== 工具方法 =====

    private LeaveRequest createLeaveRequest(Long id, Long studentId, LocalDate startDate, LocalDate endDate,
                                             BigDecimal duration, String status) {
        LeaveRequest leave = new LeaveRequest();
        leave.setId(id);
        leave.setStudentId(studentId);
        leave.setLeaveType(LeaveRequest.TYPE_SICK);
        leave.setStartDate(startDate);
        leave.setEndDate(endDate);
        leave.setDuration(duration);
        leave.setReason("生病");
        leave.setStatus(status);
        leave.setUrgent(false);
        return leave;
    }
}
