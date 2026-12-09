
package com.bx.implatform.service.impl;

import cn.hutool.core.lang.UUID;
import com.bx.implatform.IMPlatformApp;
import com.bx.implatform.dto.PrivateMessageDTO;
import com.bx.implatform.entity.PrivateMessage;
import com.bx.implatform.enums.MessageType;
import com.bx.implatform.service.PrivateMessageService;
import com.bx.implatform.session.UserSession;
import com.bx.implatform.vo.PrivateMessageVO;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = IMPlatformApp.class)
public class PrivateMessageIdempotencyTest {

    @Autowired
    private PrivateMessageService privateMessageService;

    /**
     * 验证 Spring 注入的是正常的业务代理对象
     */
    @Test
    void shouldInjectSpringManagedService() {
        assertNotNull(privateMessageService);
        assertTrue(AopUtils.isAopProxy(privateMessageService));
    }

    /**
     * 测试正常发送消息
     */
    @Test
    void shouldSendPrivateMessageSuccessfully() {

        PrivateMessageDTO dto = createDTO(
                UUID.randomUUID().toString().replace("-", ""),
                "正常发送测试消息"
        );

        PrivateMessageVO vo = sendWithSession(dto);

        assertNotNull(vo);
        assertNotNull(vo.getId());

        PrivateMessage saved = privateMessageService.getById(vo.getId());

        assertNotNull(saved);
        assertEquals(1L, saved.getSendId());
        assertEquals(2L, saved.getRecvId());
        assertEquals(dto.getLocalId(), saved.getLocalId());
    }

    /**
     * 测试相同消息重复发送
     */
    @Test
    void shouldReturnSameMessageWhenSendingDuplicateRequest() {

        PrivateMessageDTO dto = createDTO(
                UUID.randomUUID().toString().replace("-", ""),
                "重复发送幂等性测试"
        );

        // 第一次发送
        PrivateMessageVO firstVO = sendWithSession(dto);

        // 第二次使用相同 DTO 发送
        PrivateMessageVO secondVO = sendWithSession(dto);

        assertNotNull(firstVO);
        assertNotNull(secondVO);

        // 两次返回相同消息
        assertEquals(firstVO.getId(), secondVO.getId());

        // 数据库只有一条对应消息
        long count = privateMessageService.lambdaQuery()
                .eq(PrivateMessage::getSendId, 1L)
                .eq(PrivateMessage::getRecvId, 2L)
                .eq(PrivateMessage::getLocalId, dto.getLocalId())
                .count();

        assertEquals(1L, count);
    }

    /**
     * 测试两个线程并发发送相同消息
     */
    @Test
    void shouldHandleConcurrentDuplicateRequests() throws Exception {

        String localId = UUID.randomUUID().toString().replace("-", "");

        PrivateMessageDTO dto = createDTO(
                localId,
                "并发重复发送测试"
        );

        // 两个线程都准备好后，同时开始发送
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {

            Future<PrivateMessageVO> futureA = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("等待并发测试启动超时");
                }

                return sendWithSession(dto);
            });

            Future<PrivateMessageVO> futureB = executor.submit(() -> {
                ready.countDown();

                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("等待并发测试启动超时");
                }

                return sendWithSession(dto);
            });

            // 确认两个线程都已准备好
            assertTrue(ready.await(10, TimeUnit.SECONDS));

            // 同时放行
            start.countDown();

            PrivateMessageVO voA = futureA.get(30, TimeUnit.SECONDS);
            PrivateMessageVO voB = futureB.get(30, TimeUnit.SECONDS);

            assertNotNull(voA);
            assertNotNull(voB);

            // 两个请求最终应该返回同一条消息
            assertEquals(voA.getId(), voB.getId());

            // 数据库只能有一条对应记录
            long count = privateMessageService.lambdaQuery()
                    .eq(PrivateMessage::getSendId, 1L)
                    .eq(PrivateMessage::getRecvId, 2L)
                    .eq(PrivateMessage::getLocalId, localId)
                    .count();

            assertEquals(1L, count);

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }


    /**
     * 测试相同幂等键但消息内容不同的情况
     */
    @Test
    void shouldRejectDuplicateRequestWithDifferentContent() {

        String localId = UUID.randomUUID().toString().replace("-", "");

        // 第一次发送：正常保存
        PrivateMessageDTO firstDTO = createDTO(
                localId,
                "第一次发送的内容"
        );

        PrivateMessageVO firstVO = sendWithSession(firstDTO);

        // 第二次发送：复用相同 localId，但修改消息内容
        PrivateMessageDTO secondDTO = createDTO(
                localId,
                "修改后的消息内容"
        );

        // 预期服务端拒绝第二次请求
        assertThrows(
                RuntimeException.class,
                () -> sendWithSession(secondDTO)
        );

        // 数据库仍然只有第一条消息
        long count = privateMessageService.lambdaQuery()
                .eq(PrivateMessage::getSendId, 1L)
                .eq(PrivateMessage::getRecvId, 2L)
                .eq(PrivateMessage::getLocalId, localId)
                .count();

        assertEquals(1L, count);

        // 原消息内容没有被修改
        PrivateMessage saved = privateMessageService.getById(firstVO.getId());

        assertNotNull(saved);
        assertEquals("第一次发送的内容", saved.getContent());
    }


    /**
     * 构造测试消息
     */
    private PrivateMessageDTO createDTO(String localId, String content) {

        PrivateMessageDTO dto = new PrivateMessageDTO();
        dto.setLocalId(localId);
        dto.setRecvId(2L);
        dto.setContent(content);
        dto.setType(MessageType.TEXT.code());

        return dto;
    }

    /**
     * 在线程中模拟用户 1 的登录会话
     */
    private PrivateMessageVO sendWithSession(PrivateMessageDTO dto) {

        UserSession userSession = new UserSession();
        userSession.setUserId(1L);
        userSession.setTerminal(1);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute("session", userSession);

        RequestContextHolder.setRequestAttributes(
                new ServletRequestAttributes(request)
        );

        try {
            return privateMessageService.sendMessage(dto);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
