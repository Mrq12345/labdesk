package dev.labdesk.service.impl;

import dev.labdesk.entity.Device;
import dev.labdesk.entity.Knowledge;
import dev.labdesk.entity.LabUser;
import dev.labdesk.mapper.DeviceMapper;
import dev.labdesk.mapper.KnowledgeMapper;
import dev.labdesk.mapper.UserMapper;
import dev.labdesk.service.SeedService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class SeedServiceImpl implements SeedService {
    private final DeviceMapper devices;
    private final UserMapper users;
    private final KnowledgeMapper knowledge;
    private final BCryptPasswordEncoder encoder;
    private final DeviceCacheInvalidation invalidation;

    SeedServiceImpl(DeviceMapper devices, UserMapper users, KnowledgeMapper knowledge,
                    BCryptPasswordEncoder encoder, DeviceCacheInvalidation invalidation) {
        this.devices = devices;
        this.users = users;
        this.knowledge = knowledge;
        this.encoder = encoder;
        this.invalidation = invalidation;
    }

    @Override
    @Transactional
    public void initialize(String password) {
        users.seed(new LabUser(1, "admin", encoder.encode(password), "ADMIN"));
        users.seed(new LabUser(2, "alice", encoder.encode(password), "USER"));
        users.seed(new LabUser(3, "bob", encoder.encode(password), "USER"));
        devices.seed(new Device(1, "电子显微镜", true));
        devices.seed(new Device(2, "实验工作站", true));
        devices.seed(new Device(3, "光谱分析仪", false));
        knowledge.seed(new Knowledge(1, "设备预约规则", "预约,冲突,时间,booking",
                "请选择未来的起止时间。设备已停用或预约区间重叠时无法提交。两个相邻且不重叠的时段可以分别预约。"));
        knowledge.seed(new Knowledge(2, "取消预约", "取消,释放,cancel",
                "本人或管理员可以取消有效预约。取消后该记录继续保留，相关时段释放。"));
        knowledge.seed(new Knowledge(3, "故障工单处理流程", "故障,工单,报障,维修,ticket",
                "用户创建后，管理员依次受理、处理、解决；创建人或管理员可以关闭已解决工单。每次流转均可查事件。"));
        invalidation.afterCommit();
    }
}
