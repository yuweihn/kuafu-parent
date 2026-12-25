package com.yuweix.kuafu.permission.service;


import com.yuweix.kuafu.core.DateUtil;
import com.yuweix.kuafu.dao.mybatis.where.Criteria;
import com.yuweix.kuafu.dao.mybatis.where.Operator;
import com.yuweix.kuafu.permission.dao.SysAdminRoleRelDao;
import com.yuweix.kuafu.permission.dao.SysRoleDao;
import com.yuweix.kuafu.permission.dto.AdminRoleDTO;
import com.yuweix.kuafu.permission.dto.SysAdminRoleDTO;
import com.yuweix.kuafu.permission.model.SysAdminRoleRel;
import com.yuweix.kuafu.permission.model.SysRole;
import com.yuweix.kuafu.sequence.base.Sequence;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;


/**
 * @author yuwei
 */
@Service("sysAdminRoleService")
public class SysAdminRoleServiceImpl implements SysAdminRoleService {
	@Resource
	private SysAdminRoleRelDao sysAdminRoleRelDao;
	@Resource
	private SysRoleDao sysRoleDao;

	@Resource
	private Sequence seqSysAdminRoleRel;


	@Override
	public int queryAdminRoleCountByAdminId(long adminId, String keywords) {
		return sysAdminRoleRelDao.queryAdminRoleCountByAdminId(adminId, null, keywords);
	}

	@Override
	public List<AdminRoleDTO> queryAdminRoleListByAdminId(long adminId, String keywords, int pageNo, int pageSize) {
		List<AdminRoleDTO> dtoList = new ArrayList<>();
		List<SysAdminRoleDTO> arDtoList = sysAdminRoleRelDao.queryAdminRoleListByAdminId(adminId, null, keywords, pageNo, pageSize);

		if (CollectionUtils.isEmpty(arDtoList)) {
			return dtoList;
		}

		for (SysAdminRoleDTO arDto: arDtoList) {
			AdminRoleDTO dto = new AdminRoleDTO();
			dto.setId(arDto.getId());
			dto.setAdminId(arDto.getAdminId());
			dto.setRoleId(arDto.getRoleId());
			dto.setRoleNo(arDto.getRoleNo());
			dto.setRoleName(arDto.getRoleName());
			dto.setCreator(arDto.getCreator());
			dto.setCreateTime(arDto.getCreateTime() == null ? "" : DateUtil.formatDate(arDto.getCreateTime(), "yyyy-MM-dd HH:mm:ss"));
			dto.setModifier(arDto.getModifier());
			dto.setModifyTime(arDto.getModifyTime() == null ? "" : DateUtil.formatDate(arDto.getModifyTime(), "yyyy-MM-dd HH:mm:ss"));
			dtoList.add(dto);
		}
		return dtoList;
	}

	@Override
	public void addAdminRoleList(long adminId, List<Long> roleIdList, String modifier) {
		Criteria criteria = Criteria.of("admin_id", Operator.eq, adminId);
		List<SysAdminRoleRel> relList = sysAdminRoleRelDao.findList(criteria, null);

		/**
		 * 目标角色去重；已有角色收集成 Set，后续内存判断，不再逐个查库
		 */
		Set<Long> targetRoleIds = new HashSet<>();
		if (!CollectionUtils.isEmpty(roleIdList)) {
			for (Long roleId: roleIdList) {
				if (roleId != null) {
					targetRoleIds.add(roleId);
				}
			}
		}
		Set<Long> existRoleIds = new HashSet<>();

		/**
		 * 之前已经分配的角色，如果仍在待分配的角色列表中，则保留，否则加入待删除列表
		 */
		List<SysAdminRoleRel> deleteList = new ArrayList<>();
		if (!CollectionUtils.isEmpty(relList)) {
			for (SysAdminRoleRel rel: relList) {
				existRoleIds.add(rel.getRoleId());
				if (!targetRoleIds.contains(rel.getRoleId())) {
					deleteList.add(rel);
				}
			}
		}

		/**
		 * 分配新角色（只挑原列表中不存在的，循环内不再查库）
		 */
		List<SysAdminRoleRel> insertList = new ArrayList<>();
		Date now = new Date();
		for (Long roleId: targetRoleIds) {
			if (existRoleIds.contains(roleId)) {
				continue;
			}
			SysAdminRoleRel sarr = new SysAdminRoleRel();
			sarr.setId(seqSysAdminRoleRel.next());
			sarr.setAdminId(adminId);
			sarr.setRoleId(roleId);
			sarr.setCreator(modifier);
			sarr.setCreateTime(now);
			insertList.add(sarr);
		}

		/**
		 * 一次批量删除、一次批量插入，并合并清理缓存
		 */
		sysAdminRoleRelDao.batchSave(deleteList, insertList);
	}

	@Override
	public long addAdminRole(long adminId, long roleId, String creator) {
		SysAdminRoleRel rel = sysAdminRoleRelDao.queryByAdminIdAndRoleId(adminId, roleId);
		if (rel != null) {
			throw new RuntimeException("数据已存在");
		}

		long id = seqSysAdminRoleRel.next();
		rel = new SysAdminRoleRel();
		rel.setId(id);
		rel.setAdminId(adminId);
		rel.setRoleId(roleId);
		rel.setCreator(creator);
		rel.setCreateTime(new Date());
		sysAdminRoleRelDao.insertSelective(rel);
		return id;
	}

	@Override
	public AdminRoleDTO queryAdminRoleById(long id) {
		SysAdminRoleRel rel = sysAdminRoleRelDao.get(id);
		if (rel == null) {
			return null;
		}
		SysRole role = sysRoleDao.get(rel.getRoleId());

		AdminRoleDTO dto = new AdminRoleDTO();
		dto.setId(rel.getId());
		dto.setAdminId(rel.getAdminId());
		dto.setRoleId(rel.getRoleId());
		dto.setRoleNo(role == null ? "" : role.getRoleNo());
		dto.setRoleName(role == null ? "" : role.getRoleName());
		dto.setCreator(rel.getCreator());
		dto.setCreateTime(rel.getCreateTime() == null ? "" : DateUtil.formatDate(rel.getCreateTime(), "yyyy-MM-dd HH:mm:ss"));
		dto.setModifier(rel.getModifier());
		dto.setModifyTime(rel.getModifyTime() == null ? "" : DateUtil.formatDate(rel.getModifyTime(), "yyyy-MM-dd HH:mm:ss"));
		return dto;
	}

	@Override
	public void updateAdminRole(long id, long adminId, long roleId, String modifier) {
		SysAdminRoleRel rel = sysAdminRoleRelDao.get(id);
		if (rel == null) {
			throw new RuntimeException("该管理员角色[id=" + id + "]不存在");
		}
		SysAdminRoleRel rel1 = sysAdminRoleRelDao.queryByAdminIdAndRoleId(adminId, roleId);
		if (rel1 != null && rel1.getId() != id) {
			throw new RuntimeException("该管理员角色[adminId=" + adminId + ", roleId=" + roleId + "]已存在");
		}

		rel.setAdminId(adminId);
		rel.setRoleId(roleId);
		rel.setModifier(modifier);
		rel.setModifyTime(new Date());
		sysAdminRoleRelDao.updateByPrimaryKeySelective(rel);
	}

	@Override
	public void deleteAdminRole(long id) {
		sysAdminRoleRelDao.deleteByKey(id);
	}

	@Override
	public boolean hasRole(long adminId, long roleId) {
		return sysAdminRoleRelDao.hasRole(adminId, roleId);
	}
}
