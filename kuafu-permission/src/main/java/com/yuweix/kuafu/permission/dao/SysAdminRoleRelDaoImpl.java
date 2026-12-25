package com.yuweix.kuafu.permission.dao;


import com.yuweix.kuafu.permission.dto.SysAdminRoleDTO;
import com.yuweix.kuafu.permission.mapper.SysAdminRoleRelMapper;
import com.yuweix.kuafu.permission.mapper.SysRolePermissionRelMapper;
import com.yuweix.kuafu.permission.model.SysAdminRoleRel;
import com.yuweix.kuafu.permission.model.SysRolePermissionRel;
import com.yuweix.kuafu.dao.mybatis.BaseMapper;
import com.yuweix.kuafu.dao.mybatis.CacheableDao;
import com.yuweix.kuafu.dao.mybatis.where.Criteria;
import com.yuweix.kuafu.dao.mybatis.where.Operator;
import com.yuweix.kuafu.permission.common.Properties;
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
@Repository("sysAdminRoleRelDao")
public class SysAdminRoleRelDaoImpl extends CacheableDao<SysAdminRoleRel, Long> implements SysAdminRoleRelDao, ApplicationContextAware {
	@Resource
	private SysAdminRoleRelMapper sysAdminRoleRelMapper;
	@Resource
	private SysRolePermissionRelMapper sysRolePermissionRelMapper;
	@Resource
	private Properties properties;
	
	private ApplicationContext ctx;
	
	
	private static final String CACHE_KEY_HAS_ROLE = "cache.%s.has.role.%s.%s";
	private static final String CACHE_KEY_ADMIN_ROLE_BY_ADMIN_ID_ROLE_ID = "cache.%s.admin.role.by.admin.%s.role.%s";
	
	
	
	
	@Override
	public void setApplicationContext(ApplicationContext ctx) {
		this.ctx = ctx;
	}
	
	@Override
	protected BaseMapper<SysAdminRoleRel, Long> getMapper() {
		return sysAdminRoleRelMapper;
	}

	@Override
	protected String getAppName() {
		return properties.getAppName();
	}

	@Override
	protected void onchange(SysAdminRoleRel t) {
		deleteHasRoleFromCache(t.getAdminId(), t.getRoleId());
		deleteByAdminIdAndRoleIdFromCache(t.getAdminId(), t.getRoleId());
		
		deleteHasPermissionFromCache(t);
	}
	
	private void deleteHasPermissionFromCache(SysAdminRoleRel t) {
		long adminId = t.getAdminId();
		long roleId = t.getRoleId();
		SysAdminDao adminDao = ctx.getBean(SysAdminDao.class);
		int pageNo = 1;
		for (;;) {
			List<SysRolePermissionRel> rprList = sysRolePermissionRelMapper.findPageList(
					Criteria.of("role_id", Operator.eq, roleId), pageNo++, 10, null, SysRolePermissionRel.class);
			if (rprList == null || rprList.size() <= 0) {
				break;
			}
			for (SysRolePermissionRel rpr: rprList) {
				adminDao.deleteHasPermissionFromCache(adminId, rpr.getPermId());
			}
		}
	}
	
	
	@Override
	public boolean hasRole(long adminId, long roleId) {
		String key = String.format(CACHE_KEY_HAS_ROLE, getAppName(), adminId, roleId);
		Boolean res = cache.get(key);
		if (res != null) {
			return res;
		}
		
		res = sysAdminRoleRelMapper.hasRole(adminId, roleId);
		cache.put(key, res, DEFAULT_CACHE_TIMEOUT);
		return res;
	}
	
	@Override
	public void deleteHasRoleFromCache(long adminId, long roleId) {
		String key = String.format(CACHE_KEY_HAS_ROLE, getAppName(), adminId, roleId);
		cache.delete(key);
	}

	@Override
	public int queryAdminRoleCountByAdminId(Long adminId, Long roleId, String keywords) {
		return sysAdminRoleRelMapper.queryAdminRoleCountByAdminId(adminId, roleId, keywords);
	}

	@Override
	public List<SysAdminRoleDTO> queryAdminRoleListByAdminId(Long adminId, Long roleId, String keywords, int pageNo, int pageSize) {
		return sysAdminRoleRelMapper.queryAdminRoleListByAdminId(adminId, roleId, keywords, pageNo, pageSize);
	}

	@Override
	public SysAdminRoleRel queryByAdminIdAndRoleId(long adminId, long roleId) {
		String key = String.format(CACHE_KEY_ADMIN_ROLE_BY_ADMIN_ID_ROLE_ID, getAppName(), adminId, roleId);
		SysAdminRoleRel rel = cache.get(key);
		if (rel != null) {
			return rel;
		}
		
		rel = sysAdminRoleRelMapper.queryByAdminIdAndRoleId(adminId, roleId);
		if (rel != null) {
			cache.put(key, rel, DEFAULT_CACHE_TIMEOUT);
			return rel;
		} else {
			return null;
		}
	}
	
	@Override
	public void deleteByAdminIdAndRoleIdFromCache(long adminId, long roleId) {
		String key = String.format(CACHE_KEY_ADMIN_ROLE_BY_ADMIN_ID_ROLE_ID, getAppName(), adminId, roleId);
		cache.delete(key);
	}

	@Override
	public void batchSave(List<SysAdminRoleRel> deleteList, List<SysAdminRoleRel> insertList) {
		boolean hasDelete = deleteList != null && !deleteList.isEmpty();
		boolean hasInsert = insertList != null && !insertList.isEmpty();
		if (!hasDelete && !hasInsert) {
			return;
		}

		long adminId = hasDelete ? deleteList.get(0).getAdminId() : insertList.get(0).getAdminId();
		Set<Long> changedRoleIds = new HashSet<>();

		if (hasDelete) {
			List<Long> ids = new ArrayList<>();
			for (SysAdminRoleRel rel: deleteList) {
				ids.add(rel.getId());
				changedRoleIds.add(rel.getRoleId());
			}
			sysAdminRoleRelMapper.batchDeleteByIds(adminId, ids);
			for (SysAdminRoleRel rel: deleteList) {
				deleteByIdFromCache(rel.getId());
				deleteHasRoleFromCache(rel.getAdminId(), rel.getRoleId());
				deleteByAdminIdAndRoleIdFromCache(rel.getAdminId(), rel.getRoleId());
			}
		}

		if (hasInsert) {
			sysAdminRoleRelMapper.batchInsert(insertList);
			for (SysAdminRoleRel rel: insertList) {
				deleteByIdFromCache(rel.getId());
				deleteHasRoleFromCache(rel.getAdminId(), rel.getRoleId());
				deleteByAdminIdAndRoleIdFromCache(rel.getAdminId(), rel.getRoleId());
			}
		}

		// hasPermission 缓存取决于被增删角色下所有权限点的并集，一次批量查出后只对该 adminId 清理一次
		List<SysRolePermissionRel> rprList = sysRolePermissionRelMapper.findList(
				Criteria.of("role_id", Operator.in, changedRoleIds), null, SysRolePermissionRel.class);
		if (rprList == null || rprList.isEmpty()) {
			return;
		}
		Set<Long> permIds = new HashSet<>();
		for (SysRolePermissionRel rpr: rprList) {
			permIds.add(rpr.getPermId());
		}
		SysAdminDao adminDao = ctx.getBean(SysAdminDao.class);
		for (Long permId: permIds) {
			adminDao.deleteHasPermissionFromCache(adminId, permId);
		}
	}
}
