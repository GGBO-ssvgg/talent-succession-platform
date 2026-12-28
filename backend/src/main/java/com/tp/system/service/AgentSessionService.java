package com.tp.system.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.tp.common.BizException;
import com.tp.system.CurrentUser;
import com.tp.system.entity.AgentMessage;
import com.tp.system.entity.AgentSession;
import com.tp.system.mapper.AgentMessageMapper;
import com.tp.system.mapper.AgentSessionMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Agent 会话与消息持久化。
 *
 * 数据隔离：会话按 user_id 归属，列表与详情都只查当前用户的记录，
 * 防止改sessionId 就能看到别人的对话。
 */
@Service
@RequiredArgsConstructor
public class AgentSessionService {

    /** 列表最多返回多少条历史会话。 */
    private static final int LIST_LIMIT = 50;

    /** 标题最大长度，与列 varchar(128) 对齐。 */
    private static final int TITLE_MAX = 60;

    private final AgentSessionMapper sessionMapper;
    private final AgentMessageMapper messageMapper;

    public List<Map<String, Object>> list(CurrentUser user) {
        return sessionMapper.selectList(Wrappers.<AgentSession>lambdaQuery()
                        .eq(AgentSession::getUserId, user.id())
                        .orderByDesc(AgentSession::getUpdateTime)
                        .last("limit " + LIST_LIMIT))
                .stream()
                .map(s -> Map.<String, Object>of(
                        "sessionId", s.getSessionId(),
                        "title", s.getTitle() == null ? "新会话" : s.getTitle(),
                        "messageCount", s.getMessageCount() == null ? 0 : s.getMessageCount(),
                        "updateTime", s.getUpdateTime() == null ? "" : s.getUpdateTime().toString()))
                .toList();
    }

    public List<AgentMessage> messages(CurrentUser user, String sessionId) {
        requireOwner(user, sessionId);
        return messageMapper.selectList(Wrappers.<AgentMessage>lambdaQuery()
                .eq(AgentMessage::getSessionId, sessionId)
                .orderByAsc(AgentMessage::getId));
    }

    /**
     * 追加一条消息；会话不存在则自动创建。
     * 首条用户消息用作会话标题。
     */
    @Transactional
    public void append(CurrentUser user, String sessionId, String role, String content,
                       Integer costMs) {
        AgentSession session = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionId, sessionId)
                .last("limit 1"));

        if (session == null) {
            if (!ownerId(user).equals(user.id())) {
                throw BizException.of("会话不属于当前用户");
            }
            session = new AgentSession();
            session.setSessionId(sessionId);
            session.setUserId(user.id());
            session.setDeptId(user.deptId());
            session.setAgentKey("supervisor");
            session.setTitle(titleFrom(content));
            session.setMessageCount(0);
            session.setTokenUsed(0);
            session.setStatus(1);
            sessionMapper.insert(session);
        } else if (!ownerId(user).equals(session.getUserId())) {
            throw BizException.of("会话不属于当前用户");
        }

        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setAgentKey("supervisor");
        message.setContent(content);
        message.setCostMs(costMs);
        messageMapper.insert(message);

        session.setMessageCount((session.getMessageCount() == null ? 0 : session.getMessageCount()) + 1);
        sessionMapper.updateById(session);
    }

    @Transactional
    public void rename(CurrentUser user, String sessionId, String title) {
        AgentSession session = requireOwner(user, sessionId);
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) {
            throw BizException.of("标题不能为空");
        }
        session.setTitle(t.length() > TITLE_MAX ? t.substring(0, TITLE_MAX) : t);
        sessionMapper.updateById(session);
    }

    @Transactional
    public void delete(CurrentUser user, String sessionId) {
        requireOwner(user, sessionId);
        messageMapper.delete(Wrappers.<AgentMessage>lambdaQuery()
                .eq(AgentMessage::getSessionId, sessionId));
        sessionMapper.delete(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionId, sessionId));
    }

    /** 取该用户可见的历史消息，供 Agent 拼接上下文。 */
    public List<Map<String, String>> history(CurrentUser user, String sessionId, int limit) {
        if (sessionId == null || sessionId.isBlank()) {
            return List.of();
        }
        AgentSession session = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionId, sessionId)
                .last("limit 1"));
        if (session == null || !ownerId(user).equals(session.getUserId())) {
            return List.of();
        }
        return messageMapper.selectList(Wrappers.<AgentMessage>lambdaQuery()
                        .eq(AgentMessage::getSessionId, sessionId)
                        .orderByDesc(AgentMessage::getId)
                        .last("limit " + limit))
                .stream()
                .map(m -> Map.of("role", m.getRole(), "content", m.getContent() == null ? "" : m.getContent()))
                .toList();
    }

    private AgentSession requireOwner(CurrentUser user, String sessionId) {
        AgentSession session = sessionMapper.selectOne(Wrappers.<AgentSession>lambdaQuery()
                .eq(AgentSession::getSessionId, sessionId)
                .last("limit 1"));
        if (session == null || !ownerId(user).equals(session.getUserId())) {
            throw BizException.of("会话不存在或无权访问");
        }
        return session;
    }

    private Long ownerId(CurrentUser user) {
        return user.id();
    }

    /** 用首条消息生成标题，去掉换行并截断。 */
    static String titleFrom(String content) {
        if (content == null || content.isBlank()) {
            return "新会话";
        }
        String s = content.replaceAll("\\s+", " ").trim();
        return s.length() > TITLE_MAX ? s.substring(0, TITLE_MAX) : s;
    }
}