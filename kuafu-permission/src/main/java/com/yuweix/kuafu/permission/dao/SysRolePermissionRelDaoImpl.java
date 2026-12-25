package com.yuweix.kuafu.permission.dao;


import com.yuweix.kuafu.dao.mybatis.BaseMapper;
import com.yuweix.kuafu.dao.mybatis.CacheableDao;
import com.yuweix.kuafu.dao.mybatis.where.Criteria;
import com.yuweix.kuafu.dao.mybatis.where.Operator;
import com.yuweix.kuafu.permission.common.Properties;
import com.yuweix.kuafu.permission.mapper.SysAdminRoleRelMapper;
import com.yuweix.kuafu.permission.mapper.SysRolePermissionRelMapper;
import com.yuweix.kuafu.permission.model.SysAdminRoleRel;
import com.yuweix.kuafu.permission.model.SysRolePermissionRel;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Repository;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;


/**
 * @author yuwei
 */
@Repository("sysRolePermissionRelDao")
public class SysRolePermissionRelDaoImpl extends CacheableDao<SysRolePermissionRel, Long> implements SysRolePermissionRelDao, ApplicationContextAware {
	@Resource
	private SysRolePermissionRelMapper sysRolePermissionRelMapper;
	@Resource
	private SysAdminRoleRelMapper sysAdminRoleRelMapper;
	@Resource
	private Properties properties;
	
	private ApplicationContext ctx;
	
	
	private static final String CACHE_KEY_RPR_BY_ROLE_PERM = "cache.%s.role.perm.rel.by.role.%s.perm.%s";
	
	
	
	
	@Override
	public void setApplicationContext(ApplicationContext ctx) {
		this.ctx = ctx;
	}
	
	@Override
	protected BaseMapper<SysRolePermissionRel, Long> getMapper() {
		return sysRolePermissionRelMapper;
	}

	@Override
	protected String getAppName() {
		return properties.getAppName();
	}
	
	@Override
	protected void onchange(SysRolePermissionRel t) {
		deleteByRoleIdAndPermIdFromCache(t.getRoleId(), t.getPermId());
		deleteHasPermissionFromCache(t);
	}
	
	private void deleteHasPermissionFromCache(SysRolePermissionRel t) {
		long permId = t.getPermId();
		long roleId = t.getRoleId();
		SysAdminDao adminDao = ctx.getBean(SysAdminDao.class);
		int pageNo = 1;
		for (;;) {
			List<SysAdminRoleRel> arrList = sysAdminRoleRelMapper.findPageList(
					Criteria.of("role_id", Operator.eq, roleId), pageNo++, 10, null, SysAdminRoleRel.class);
			if (arrList == null || arrList.size() <= 0) {
				break;
			}
			for (SysAdminRoleRel arr: arrList) {
				adminDao.deleteHasPermissionFromCache(arr.getAdminId(), permId);
			}
		}
	}

	@Override
	public List<SysRolePermissionRel> queryListByRoleId(long roleId) {
		return sysRolePermissionRelMapper.queryListByRoleId(roleId);
	}

	@Override
	public List<Long> queryPermIdListByRoleId(long roleId) {
		return sysRolePermissionRelMapper.queryPermIdListByRoleId(roleId);
	}

	@Override
	public SysRolePermissionRel queryByRoleIdAndPermId(long roleId, long permId) {
		String key = String.format(CACHE_KEY_RPR_BY_ROLE_PERM, getAppName(), roleId, permId);
		SysRolePermissionRel rel = cache.get(key);
		if (rel != null) {
			return rel;
		}
		
		rel = sysRolePermissionRelMapper.queryByRoleIdAndPermId(roleId, permId);
		if (rel != null) {
			cache.put(key, rel, DEFAULT_CACHE_TIMEOUT);
			return rel;
		} else {
			return null;
		}
	}
	
	@Override
	public void deleteByRoleIdAndPermIdFromCache(long roleId, long permId) {
		String key = String.format(CACHE_KEY_RPR_BY_ROLE_PERM, getAppName(), roleId, permId);
		cache.delete(key);
	}

	@Override
	public void batchSave(List<SysRolePermissionRel> deleteList, List<SysRolePermissionRel> insertList) {
		boolean hasDelete = deleteList != null && !deleteList.isEmpty();
		boolean hasInsert = insertList != null && !insertList.isEmpty();
		if (!hasDelete && !hasInsert) {
			return;
		}

		long roleId = hasDelete ? deleteList.get(0).getRoleId() : insertList.get(0).getRoleId();
		Set<Long> changedPermIds = new HashSet<>();

		if (hasDelete) {
			List<Long> ids = new ArrayList<>();
			for (SysRolePermissionRel rel: deleteList) {
				ids.add(rel.getId());
				changedPermIds.add(rel.getPermId());
			}
			sysRolePermissionRelMapper.batchDeleteByIds(roleId, ids);
			for (SysRolePermissionRel rel: deleteList) {
				deleteByIdFromCache(rel.getId());
				deleteByRoleIdAndPermIdFromCache(rel.getRoleId(), rel.getPermId());
			}
		}

		if (hasInsert) {
			sysRolePermissionRelMapper.batchInsert(insertList);
			for (SysRolePermissionRel rel: insertList) {
				deleteByIdFromCache(rel.getId());
				deleteByRoleIdAndPermIdFromCache(rel.getRoleId(), rel.getPermId());
			}
		}

		// hasPermission 缓存只依赖“变更的 permId + 拥有该角色的 adminId”，管理员列表只查一次，避免逐条翻页查询
		SysAdminDao adminDao = ctx.getBean(SysAdminDao.class);
		List<SysAdminRoleRel> arrList = sysAdminRoleRelMapper.findList(
				Criteria.of("role_id", Operator.eq, roleId), null, SysAdminRoleRel.class);
		if (arrList == null || arrList.isEmpty()) {
			return;
		}
		Set<Long> adminIds = new HashSet<>();
		for (SysAdminRoleRel arr: arrList) {
			adminIds.add(arr.getAdminId());
		}
		for (Long adminId: adminIds) {
			for (Long permId: changedPermIds) {
				adminDao.deleteHasPermissionFromCache(adminId, permId);
			}
		}
	}
}

