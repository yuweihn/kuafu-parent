package com.yuweix.kuafu.permission.service;


import com.yuweix.kuafu.permission.dao.SysRolePermissionRelDao;
import com.yuweix.kuafu.permission.model.SysRolePermissionRel;
import com.yuweix.kuafu.sequence.base.Sequence;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.*;


/**
 * @author yuwei
 */
@Service("sysRolePermissionService")
public class SysRolePermissionServiceImpl implements SysRolePermissionService {
	@Resource
	private SysRolePermissionRelDao sysRolePermissionRelDao;

	@Resource
	private Sequence seqSysRolePermissionRel;


	@Override
	public List<Long> queryPermissionIdListByRoleId(long roleId) {
		return sysRolePermissionRelDao.queryPermIdListByRoleId(roleId);
	}

	@Override
	public void saveRolePermission(long roleId, List<Long> permIdList, String modifier) {
		List<SysRolePermissionRel> relList = sysRolePermissionRelDao.queryListByRoleId(roleId);

		/**
		 * 目标权限去重；已有权限收集成 Set，后续内存判断，不再逐个查库
		 */
		Set<Long> targetPermIds = new HashSet<>();
		if (!CollectionUtils.isEmpty(permIdList)) {
			for (Long permId: permIdList) {
				if (permId != null) {
					targetPermIds.add(permId);
				}
			}
		}
		Set<Long> existPermIds = new HashSet<>();

		/**
		 * 之前已经分配的权限，如果仍在待分配的权限列表中，则保留，否则加入待删除列表
		 */
		List<SysRolePermissionRel> deleteList = new ArrayList<>();
		if (!CollectionUtils.isEmpty(relList)) {
			for (SysRolePermissionRel rel: relList) {
				existPermIds.add(rel.getPermId());
				if (!targetPermIds.contains(rel.getPermId())) {
					deleteList.add(rel);
				}
			}
		}

		/**
		 * 分配新权限（只挑原列表中不存在的，循环内不再查库）
		 */
		List<SysRolePermissionRel> insertList = new ArrayList<>();
		Date now = new Date();
		for (Long permId: targetPermIds) {
			if (existPermIds.contains(permId)) {
				continue;
			}
			SysRolePermissionRel rel0 = new SysRolePermissionRel();
			rel0.setId(seqSysRolePermissionRel.next());
			rel0.setRoleId(roleId);
			rel0.setPermId(permId);
			rel0.setCreator(modifier);
			rel0.setCreateTime(now);
			insertList.add(rel0);
		}

		/**
		 * 一次批量删除、一次批量插入，并合并清理缓存
		 */
		sysRolePermissionRelDao.batchSave(deleteList, insertList);
	}
}
