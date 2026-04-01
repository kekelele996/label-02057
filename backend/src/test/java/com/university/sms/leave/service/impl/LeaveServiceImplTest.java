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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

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

    @BeforeEach
    void setUp() {
        testStudent = new Student();
        testStudent.setId(1L);
        testStudent.setStudentNo("2024001");
        testStudent.setName("张三");
        testStudent.setDepartment("计算机学院");
        testStudent.setClassNo("软工2401");
    }

    // ===== 提交请假测试 =====

    @Nested
    @DisplayName("submitLeave - 提交请假申请")
    class SubmitLeaveTests {

        @Test
        @DisplayName("结束日期早于开始日期时抛出异常")
        void shouldThrowException_whenEndDateBeforeStartDate() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType("SICK");
            dto.setStartDate(LocalDate.of(2025, 4, 5));
            dto.setEndDate(LocalDate.of(2025, 4, 1));
            dto.setReason("生病");

            assertThatThrownBy(() -> leaveService.submitLeave(1L, dto))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("结束日期不能早于开始日期");
            verify(leaveRequestMapper, never()).insert(any());
        }

        @ParameterizedTest(name = "开始日期 {0}, 结束日期 {1} -> 天数 {2}")
        @CsvSource({
                "2025-04-01, 2025-04-01, 1",
                "2025-04-01, 2025-04-02, 2",
                "2025-04-01, 2025-04-03, 3",
                "2025-04-01, 2025-04-04, 4"
        })
        @DisplayName("请假天数计算正确（包含首尾两天）")
        void shouldCalculateDaysCorrectly(String startStr, String endStr, int expectedDays) {
            LocalDate start = LocalDate.parse(startStr);
            LocalDate end = LocalDate.parse(endStr);

            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType("SICK");
            dto.setStartDate(start);
            dto.setEndDate(end);
            dto.setReason("生病");

            doAnswer(invocation -> {
                LeaveRequest leave = invocation.getArgument(0);
                leave.setId(1L);
                return null;
            }).when(leaveRequestMapper).insert(any());

            Long result = leaveService.submitLeave(1L, dto);

            assertThat(result).isEqualTo(1L);
            verify(leaveRequestMapper).insert(argThat(leave ->
                    leave.getDuration().intValue() == expectedDays &&
                            leave.getStatus().equals(LeaveRequest.STATUS_PENDING)
            ));
        }

        @Test
        @DisplayName("请假申请状态初始化为待审批")
        void shouldSetStatusToPending() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType("SICK");
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 2));
            dto.setReason("生病");

            leaveService.submitLeave(1L, dto);

            verify(leaveRequestMapper).insert(argThat(leave ->
                    leave.getStatus().equals(LeaveRequest.STATUS_PENDING)
            ));
        }

        @Test
        @DisplayName("紧急请假标记正确")
        void shouldSetUrgentFlag() {
            LeaveRequestDTO dto = new LeaveRequestDTO();
            dto.setLeaveType("SICK");
            dto.setStartDate(LocalDate.of(2025, 4, 1));
            dto.setEndDate(LocalDate.of(2025, 4, 2));
            dto.setReason("紧急事情");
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

            assertThatThrownBy(() -> leaveService.approveLeave(999L, dto, 1L, "王辅导员", "COUNSELOR"))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("请假2天及以下，辅导员审批直接通过")
        void shouldApproveDirectly_whenDaysLessThanOrEqualTo3AndCounselorApproved() {
            LeaveRequest leave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 1L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_APPROVED)
            ));
        }

        @Test
        @DisplayName("请假恰好3天，辅导员审批直接通过")
        void shouldApproveDirectly_whenDaysExactly3AndCounselorApproved() {
            LeaveRequest leave = createLeave(1L, 1L, 3, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意");

            leaveService.approveLeave(1L, dto, 1L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_APPROVED)
            ));
        }

        @Test
        @DisplayName("请假超过3天，辅导员审批后转院系领导审批")
        void shouldEscalateToDepartmentHead_whenDaysMoreThan3AndCounselorApproved() {
            LeaveRequest leave = createLeave(1L, 1L, 4, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意，转院系领导审批");

            leaveService.approveLeave(1L, dto, 1L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_COUNSELOR_APPROVED)
            ));
        }

        @Test
        @DisplayName("辅导员拒绝审批，直接标记为拒绝")
        void shouldReject_whenCounselorDisapproved() {
            LeaveRequest leave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("理由不充分");

            leaveService.approveLeave(1L, dto, 1L, "王辅导员", "COUNSELOR");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_REJECTED)
            ));
        }

        @Test
        @DisplayName("审批记录正确保存")
        void shouldSaveApprovalRecord() {
            LeaveRequest leave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("同意请假");

            leaveService.approveLeave(1L, dto, 10L, "王辅导员", "COUNSELOR");

            verify(approvalMapper).insert(argThat(approval ->
                    approval.getLeaveRequestId().equals(1L) &&
                            approval.getApproverId().equals(10L) &&
                            approval.getApproverName().equals("王辅导员") &&
                            approval.getApproverRole().equals("COUNSELOR") &&
                            approval.getAction().equals("APPROVE") &&
                            approval.getComment().equals("同意请假")
            ));
        }
    }

    // ===== 院系领导审批测试 =====

    @Nested
    @DisplayName("approveLeave - 院系领导审批")
    class DepartmentHeadApprovalTests {

        @Test
        @DisplayName("院系领导批准后直接通过")
        void shouldApprove_whenDepartmentHeadApproved() {
            LeaveRequest leave = createLeave(1L, 1L, 4, LeaveRequest.STATUS_COUNSELOR_APPROVED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(true);
            dto.setComment("院系领导批准");

            leaveService.approveLeave(1L, dto, 2L, "李院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_APPROVED)
            ));
        }

        @Test
        @DisplayName("院系领导拒绝审批，直接标记为拒绝")
        void shouldReject_whenDepartmentHeadDisapproved() {
            LeaveRequest leave = createLeave(1L, 1L, 4, LeaveRequest.STATUS_COUNSELOR_APPROVED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO dto = new LeaveApprovalDTO();
            dto.setApproved(false);
            dto.setComment("请假时间过长");

            leaveService.approveLeave(1L, dto, 2L, "李院长", "DEPARTMENT_HEAD");

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_REJECTED)
            ));
        }

        @Test
        @DisplayName("完整审批流程：待审批 -> 辅导员已批 -> 已批准")
        void shouldCompleteFullApprovalFlow() {
            LeaveRequest leave = createLeave(1L, 1L, 4, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO approveDto = new LeaveApprovalDTO();
            approveDto.setApproved(true);
            approveDto.setComment("辅导员同意");

            leaveService.approveLeave(1L, approveDto, 1L, "王辅导员", "COUNSELOR");

            assertThat(leave.getStatus()).isEqualTo(LeaveRequest.STATUS_COUNSELOR_APPROVED);

            leaveService.approveLeave(1L, approveDto, 2L, "李院长", "DEPARTMENT_HEAD");

            assertThat(leave.getStatus()).isEqualTo(LeaveRequest.STATUS_APPROVED);
        }

        @Test
        @DisplayName("拒绝流程：待审批 -> 已拒绝")
        void shouldCompleteRejectionFlow() {
            LeaveRequest leave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(leave);

            LeaveApprovalDTO rejectDto = new LeaveApprovalDTO();
            rejectDto.setApproved(false);
            rejectDto.setComment("理由不充分");

            leaveService.approveLeave(1L, rejectDto, 1L, "王辅导员", "COUNSELOR");

            assertThat(leave.getStatus()).isEqualTo(LeaveRequest.STATUS_REJECTED);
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

            assertThatThrownBy(() -> leaveService.registerReturn(999L, LocalDate.of(2025, 4, 5)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("请假记录不存在");
        }

        @Test
        @DisplayName("只有已批准的请假才能销假")
        void shouldThrowException_whenLeaveNotApproved() {
            LeaveRequest pendingLeave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_PENDING);
            when(leaveRequestMapper.selectById(1L)).thenReturn(pendingLeave);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.of(2025, 4, 5)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("只有已批准的请假才能销假");
        }

        @Test
        @DisplayName("已批准的请假可以正常销假")
        void shouldCompleteReturn_whenLeaveIsApproved() {
            LeaveRequest approvedLeave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_APPROVED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(approvedLeave);
            LocalDate returnDate = LocalDate.of(2025, 4, 3);

            leaveService.registerReturn(1L, returnDate);

            verify(leaveRequestMapper).updateById(argThat(l ->
                    l.getStatus().equals(LeaveRequest.STATUS_COMPLETED) &&
                            l.getReturnDate().equals(returnDate)
            ));
        }

        @Test
        @DisplayName("已拒绝的请假不能销假")
        void shouldThrowException_whenLeaveIsRejected() {
            LeaveRequest rejectedLeave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_REJECTED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(rejectedLeave);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.of(2025, 4, 5)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("只有已批准的请假才能销假");
        }

        @Test
        @DisplayName("已销假的请假不能重复销假")
        void shouldThrowException_whenLeaveAlreadyCompleted() {
            LeaveRequest completedLeave = createLeave(1L, 1L, 2, LeaveRequest.STATUS_COMPLETED);
            when(leaveRequestMapper.selectById(1L)).thenReturn(completedLeave);

            assertThatThrownBy(() -> leaveService.registerReturn(1L, LocalDate.of(2025, 4, 5)))
                    .isInstanceOf(BusinessException.class)
                    .hasMessage("只有已批准的请假才能销假");
        }
    }

    // ===== 工具方法 =====

    private LeaveRequest createLeave(Long id, Long studentId, int days, String status) {
        LeaveRequest leave = new LeaveRequest();
        leave.setId(id);
        leave.setStudentId(studentId);
        leave.setLeaveType("SICK");
        leave.setStartDate(LocalDate.of(2025, 4, 1));
        leave.setEndDate(LocalDate.of(2025, 4, 1).plusDays(days - 1));
        leave.setDuration(new BigDecimal(days));
        leave.setReason("测试请假");
        leave.setStatus(status);
        leave.setUrgent(false);
        return leave;
    }
}
