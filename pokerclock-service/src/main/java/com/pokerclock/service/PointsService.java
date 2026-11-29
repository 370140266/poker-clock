package com.pokerclock.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.dto.PointsAdjustRequest;
import com.pokerclock.model.dto.PointsUserSaveRequest;
import com.pokerclock.model.entity.PointTransaction;
import com.pokerclock.model.entity.PointUser;
import com.pokerclock.model.vo.PointTransactionVO;
import com.pokerclock.model.vo.PointUserVO;
import com.pokerclock.model.vo.PublicPointsVO;
import com.pokerclock.service.mapper.PointTransactionMapper;
import com.pokerclock.service.mapper.PointUserMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class PointsService {

    private final PointUserMapper userMapper;
    private final PointTransactionMapper transactionMapper;

    public PointsService(PointUserMapper userMapper, PointTransactionMapper transactionMapper) {
        this.userMapper = userMapper;
        this.transactionMapper = transactionMapper;
    }

    public List<PointUserVO> listUsers(String keyword) {
        QueryWrapper<PointUser> wrapper = new QueryWrapper<PointUser>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String value = keyword.trim();
            wrapper.and(w -> w.like("name", value).or().like("phone", value));
        }
        wrapper.orderByDesc("active").orderByDesc("id");
        List<PointUser> users = userMapper.selectList(wrapper);
        List<PointUserVO> result = new ArrayList<PointUserVO>();
        for (PointUser user : users) {
            result.add(toVO(user, true));
        }
        return result;
    }

    @Transactional
    public PointUserVO createUser(PointsUserSaveRequest request) {
        String name = trimToEmpty(request.getName());
        if (name.isEmpty()) {
            throw BizException.badRequest("请输入用户姓名");
        }
        checkDuplicateName(name, null);
        PointUser user = new PointUser();
        user.setName(name);
        user.setPhone(trimToNull(request.getPhone()));
        user.setNote(trimToNull(request.getNote()));
        user.setPublicToken(newToken());
        user.setBalance(0L);
        user.setActive(request.getActive() == null ? Boolean.TRUE : request.getActive());
        userMapper.insert(user);
        return toVO(user, true);
    }

    @Transactional
    public PointUserVO updateUser(Long id, PointsUserSaveRequest request) {
        PointUser user = requireUser(id);
        String name = trimToEmpty(request.getName());
        if (name.isEmpty()) {
            throw BizException.badRequest("请输入用户姓名");
        }
        checkDuplicateName(name, id);
        user.setName(name);
        user.setPhone(trimToNull(request.getPhone()));
        user.setNote(trimToNull(request.getNote()));
        if (request.getActive() != null) {
            user.setActive(request.getActive());
        }
        userMapper.updateById(user);
        return toVO(user, true);
    }

    @Transactional
    public PointUserVO adjust(Long id, PointsAdjustRequest request) {
        if (request == null || request.getDelta() == null || request.getDelta() == 0L) {
            throw BizException.badRequest("积分变动值不能为 0");
        }
        String reason = trimToEmpty(request.getReason());
        if (reason.isEmpty()) {
            throw BizException.badRequest("请填写积分变动原因");
        }
        requireUser(id);
        long delta = request.getDelta();
        int updated = userMapper.adjustBalance(id, delta, System.currentTimeMillis());
        if (updated == 0) {
            PointUser current = userMapper.selectById(id);
            if (current == null) {
                throw BizException.notFound("积分用户不存在");
            }
            if (!Boolean.TRUE.equals(current.getActive())) {
                throw BizException.badRequest("该积分账户已停用");
            }
            throw BizException.badRequest("积分不足，当前余额为 " + (current.getBalance() == null ? 0L : current.getBalance()));
        }
        PointUser user = requireUser(id);
        PointTransaction transaction = new PointTransaction();
        transaction.setUserId(id);
        transaction.setDelta(delta);
        transaction.setBalanceAfter(user.getBalance());
        transaction.setReason(reason);
        transaction.setCreatedAt(System.currentTimeMillis());
        transactionMapper.insert(transaction);
        return toVO(user, true);
    }

    public List<PointTransactionVO> transactions(Long userId) {
        requireUser(userId);
        List<PointTransaction> list = transactionMapper.selectList(new QueryWrapper<PointTransaction>()
                .eq("user_id", userId)
                .orderByDesc("id")
                .last("LIMIT 200"));
        List<PointTransactionVO> result = new ArrayList<PointTransactionVO>();
        for (PointTransaction item : list) {
            result.add(toTransactionVO(item));
        }
        return result;
    }

    public PublicPointsVO publicView(String token) {
        String normalized = trimToEmpty(token);
        if (normalized.isEmpty()) {
            throw BizException.notFound("积分账户不存在");
        }
        PointUser user = userMapper.selectOne(new QueryWrapper<PointUser>()
                .eq("public_token", normalized)
                .eq("active", true));
        if (user == null) {
            throw BizException.notFound("积分账户不存在或已停用");
        }
        PublicPointsVO vo = new PublicPointsVO();
        vo.setName(user.getName());
        vo.setBalance(user.getBalance() == null ? 0L : user.getBalance());
        vo.setCreatedAt(user.getCreatedAt());
        List<PointTransaction> list = transactionMapper.selectList(new QueryWrapper<PointTransaction>()
                .eq("user_id", user.getId())
                .orderByDesc("id")
                .last("LIMIT 100"));
        for (PointTransaction item : list) {
            vo.getTransactions().add(toTransactionVO(item));
        }
        return vo;
    }

    private PointUser requireUser(Long id) {
        PointUser user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("积分用户不存在");
        }
        return user;
    }

    private void checkDuplicateName(String name, Long excludeId) {
        QueryWrapper<PointUser> wrapper = new QueryWrapper<PointUser>().eq("name", name);
        if (excludeId != null) {
            wrapper.ne("id", excludeId);
        }
        Long count = userMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw BizException.conflict("已存在同名积分用户：" + name);
        }
    }

    private String newToken() {
        for (int i = 0; i < 5; i++) {
            String token = UUID.randomUUID().toString().replace("-", "");
            Long count = userMapper.selectCount(new QueryWrapper<PointUser>().eq("public_token", token));
            if (count == null || count == 0) {
                return token;
            }
        }
        throw new BizException(500, "生成积分查询令牌失败，请重试");
    }

    private PointUserVO toVO(PointUser user, boolean withCount) {
        PointUserVO vo = new PointUserVO();
        vo.setId(user.getId());
        vo.setName(user.getName());
        vo.setPhone(user.getPhone());
        vo.setNote(user.getNote());
        vo.setPublicToken(user.getPublicToken());
        vo.setBalance(user.getBalance() == null ? 0L : user.getBalance());
        vo.setActive(Boolean.TRUE.equals(user.getActive()));
        vo.setCreatedAt(user.getCreatedAt());
        vo.setUpdatedAt(user.getUpdatedAt());
        if (withCount) {
            Long count = transactionMapper.selectCount(new QueryWrapper<PointTransaction>()
                    .eq("user_id", user.getId()));
            vo.setTransactionCount(count == null ? 0L : count);
        }
        return vo;
    }

    private PointTransactionVO toTransactionVO(PointTransaction item) {
        PointTransactionVO vo = new PointTransactionVO();
        vo.setId(item.getId());
        vo.setUserId(item.getUserId());
        vo.setDelta(item.getDelta());
        vo.setBalanceAfter(item.getBalanceAfter());
        vo.setReason(item.getReason());
        vo.setCreatedAt(item.getCreatedAt());
        return vo;
    }

    private String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
