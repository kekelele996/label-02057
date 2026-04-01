package com.university.sms.leave.service.impl;

import com.university.sms.common.exception.BusinessException;
import com.university.sms.leave.dto.LeaveApprovalDTO;
import com.university.sms.leave.dto.LeaveRequestDTO;
import com.university.sms.leave.entity.LeaveApproval;
import com.university.sms.leave.entity.LeaveRequest;
import com.university.sms.leave.mapper.LeaveApprovalMapper;
import com.university.sms.leave.mapper.LeaveRequestMapper;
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

    @InjectMocks
    private LeaveServiceImpl leaveService;

    private LeaveRequest pendingLeave2Days;
    private LeaveRequest pendingLeave3Days;
    private LeaveRequest pendingLeave4Days;
    private LeaveRequest approvedLeave;
    private LeaveRequest counselorApprovedLeave;

    @BeforeEach
    void setUp() {
        pendingLeave2Days = createLeaveRequest(1L, 1L, LocalDate.of(2025, 4, 1),
                LocalDate.of(2025, 4, 2), new BigDecimal("2"), LeaveRequest.STATUS_PENDING);
        pendingLeave3Days = createLeaveRequest(2L, 1L, LocalDate.of(2025, 4, 1),
                LocalDate.of(2025, 4, 3), new BigDecimal("3"), LeaveRequest.STATUS_PENDING);
        pendingLeave4Days = createLeaveRequest(3L, 1L, LocalDate.of(2025, 4, 1),
                LocalDate.of(2025, 4, 4), new BigDecimal("4"), LeaveRequest.STATUS_PENDING);
        approvedLeave = createLeaveRequest(4L, 1L, LocalDate.of(2025, 4, 1),
                LocalDate.of(2025, 4, 2), new BigDecimal("2"), LeaveRequest.STATUS_APPROVED);
        counselorApprovedLeave = createLeaveRequest(5L, 1L, LocalDate.of(2025, 4, 1),
                LocalDate.of(2025, 4, 4), new BigDecimal("4"), LeaveRequest.STATUS_COUNSELOR_APPROVED);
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
            dto.setStartDate(LocalDate.of(2025, 4, 5));
            dto.setEndDate(LocalDate.of(2025, 4, 1));
            dto.setReason("感冒发烧");

            assertThatThrownBy(() -> leaveService.submitLeave(1L, dto))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("结束日期不能早于开始日期");

            verify(leaveRequestMapper, never()).insert(any());
        }

        @Test
        @DisplayName("同一天请假计算为1天")
        void shouldCalculateOneDay_whenSameDay() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 1));
            dto.setReason("感冒发烧");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                    leave.getDuration().compareTo(new BigDecimal("1")) == 0
            ));
        }

        @Test
        @DisplayName("跨天请假天数计算正确")
        void shouldCalculateDaysCorrectly_whenMultipleDays() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_PERSONAL);
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 5));
            dto.setReason("回家办事");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                    leave.getDuration().compareTo(new BigDecimal("5")) == 0
            ));
        }

        @Test
        @DisplayName("新提交的请假状态为 PENDING")
        void shouldSetStatusToPending_whenSubmit() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_OFFICIAL);
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 2));
            dto.setReason("参加比赛");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                    LeaveRequest.STATUS_PENDING.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("紧急请假标记正确设置")
        void shouldSetUrgentFlag_whenUrgent() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType(LeaveRequest.TYPE_SICK);
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 2));
            dto.setReason("急性肠胃炎");
            dto.setUrgent(true);

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                    Boolean.TRUE.equals(leave.getUrgent())
            ));
        }
    }

    // ===== 辅导员审批测试 =====

    @Nested
    @DisplayName("approveLeave - 辅导员审批")
    class CounselorApprovalTests {

        @Test
        @DisplayName("请假记录不存在时抛出异常")
        void shouldThrowException_whenLeaveNotFound() {
            when(leaveRequestMapper.selectById(999L)).thenReturn(null);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            assertThatThrownBy(() -> leaveService.approveLeave(999L, dto, 100L, "王老师", "COUNSELOR"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("请假2天及以下：辅导员批准后直接通过")
        void shouldApproveDirectly_when2DaysAndCounselorApproves() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave2Days);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("情况属实，同意");

            leaveService.approveLeave(1L, dto, 100L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_APPROVED.equals(leave.getStatus())
            ));
            verify(approvalMapper).insert(any(LeaveApproval.class));
        }

        @Test
        @DisplayName("请假恰好3天：辅导员批准后直接通过（边界值）")
        void shouldApproveDirectly_whenExactly3DaysAndCounselorApproves() {
            when(leaveRequestMapper.selectById(2L)).thenReturn(pendingLeave3Days);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("情况属实，同意");

            leaveService.approveLeave(2L, dto, 100L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_APPROVED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("请假4天及以上：辅导员批准后转院系领导审批")
        void shouldEscalate_whenMoreThan3DaysAndCounselorApproves() {
            when(leaveRequestMapper.selectById(3L)).thenReturn(pendingLeave4Days);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("情况属实，转院系领导审批");

            leaveService.approveLeave(3L, dto, 100L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_COUNSELOR_APPROVED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("辅导员拒绝：状态直接变为 REJECTED")
        void shouldReject_whenCounselorRejects() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave2Days);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("理由不充分，不予批准");

            leaveService.approveLeave(1L, dto, 100L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_REJECTED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("审批记录正确保存")
        void shouldSaveApprovalRecord_whenProcessApproval() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave2Days);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 100L, "王辅导员", "COUNSELOR");

            verify(approvalMapper).insert(argThat(approval ->
                    approval.getLeaveRequestId().equals(1L) &&
                    approval.getApproverId().equals(100L) &&
                    approval.getApproverName().equals("王辅导员") &&
                    approval.getApproverRole().equals("COUNSELOR") &&
                    "APPROVE".equals(approval.getAction()) &&
                    approval.getComment().equals("同意")
            ));
        }
    }

    // ===== 院系领导审批测试 =====

    @Nested
    @DisplayName("approveLeave - 院系领导审批")
    class DepartmentHeadApprovalTests {

        @Test
        @DisplayName("院系领导批准：状态变为 APPROVED")
        void shouldSetToApproved_whenDepartmentHeadApproves() {
            when(leaveRequestMapper.selectById(5L)).thenReturn(counselorApprovedLeave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(5L, dto, 200L, "李院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_APPROVED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("院系领导拒绝：状态变为 REJECTED")
        void shouldReject_whenDepartmentHeadRejects() {
            when(leaveRequestMapper.selectById(5L)).thenReturn(counselorApprovedLeave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("与教学安排冲突，不予批准");

            leaveService.approveLeave(5L, dto, 200L, "李院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_REJECTED.equals(leave.getStatus())
            ));
        }

        @Test
        @DisplayName("完整审批流程：PENDING → COUNSELOR_APPROVED → APPROVED")
        void shouldCompleteApprovalFlowCorrectly() {
            LeaveRequest pending = createLeaveRequest(10L, 1L, LocalDate.of(2025, 4, 1),
                    LocalDate.of(2025, 4, 5), new BigDecimal("5"), LeaveRequest.STATUS_PENDING);

            when(leaveRequestMapper.selectById(10L)).thenReturn(pending);

            LeaveApprovalDTO approveDto = new LeaveApprovalDTO();
            approveDto.setApproved(true);
            approveDto.setComment("情况属实");

            leaveService.approveLeave(10L, approveDto, 100L, "王辅导员", "COUNSELOR");

            assertThat(pending.getStatus()).isEqualTo(LeaveRequest.STATUS_COUNSELOR_APPROVED);

            leaveService.approveLeave(10L, approveDto, 200L, "李院长", "DEPARTMENT_HEAD");

            assertThat(pending.getStatus()).isEqualTo(LeaveRequest.STATUS_APPROVED);
        }
    }

    // ===== 销假测试 =====

    @Nested
    @DisplayName("registerReturn - 销假处理")
    class RegisterReturnTests {

        @Test
        @DisplayName("请假记录不存在时抛出异常")
        void shouldThrowException_whenLeaveNotFound() {
            when(leaveRequestMapper.selectById(999L)).thenReturn(null);

            assertThatThrownBy(() -> leaveService.registerReturn(999L, LocalDate.of(2025, 4, 3)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("只有已批准的请假才能销假")
        void shouldThrowException_whenLeaveNotApproved() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave2Days);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.of(2025, 4, 3)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("只有已批准的请假才能销假");
        }

        @Test
        @DisplayName("PENDING 状态不能销假")
        void shouldThrowException_whenStatusPending() {
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave2Days);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.of(2025, 4, 3)))
                    .isInstanceOf(BusinessException.class);
        }

        @Test
        @DisplayName("COUNSELOR_APPROVED 状态不能销假")
        void shouldThrowException_whenStatusCounselorApproved() {
            when(leaveRequestMapper.selectById(5L)).thenReturn(counselorApprovedLeave);

            assertThatThrownBy(() -> leaveService.registerReturn(5L, LocalDate.of(2025, 4, 5)))
                    .isInstanceOf(BusinessException.class);
        }

        @Test
        @DisplayName("已批准的请假销假后状态变为 COMPLETED")
        void shouldSetToCompleted_whenRegisterReturn() {
            when(leaveRequestMapper.selectById(4L)).thenReturn(approvedLeave);

            leaveService.registerReturn(4L, LocalDate.of(2025, 4, 3));

            verify(leaveRequestMapper).updateById(argThat(leave ->
                    LeaveRequest.STATUS_COMPLETED.equals(leave.getStatus()) &&
                    leave.getReturnDate().equals(LocalDate.of(2025, 4, 3))
            ));
        }
    }

    // ===== 工具方法 =====

    private LeaveRequest createLeaveRequest(Long id, Long studentId, LocalDate startDate,
                                            LocalDate endDate, BigDecimal duration, String status) {
        LeaveRequest leave = new LeaveRequest();
        leave.setId(id);
        leave.setStudentId(studentId);
        leave.setLeaveType(LeaveRequest.TYPE_SICK);
        leave.setStartDate(startDate);
        leave.setEndDate(endDate);
        leave.setDuration(duration);
        leave.setReason("测试请假");
        leave.setStatus(status);
        leave.setUrgent(false);
        return leave;
    }
}
