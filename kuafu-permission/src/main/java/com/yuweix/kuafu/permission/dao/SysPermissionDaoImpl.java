package com.yuweix.kuafu.permission.dao;


import com.yuweix.kuafu.dao.mybatis.BaseMapper;
import com.yuweix.kuafu.dao.mybatis.CacheableDao;
import com.yuweix.kuafu.permission.common.Properties;
import com.yuweix.kuafu.permission.mapper.SysPermissionMapper;
import com.yuweix.kuafu.permission.model.SysPermission;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Repository;

import java.util.*;


/**
 * @author yuwei
 */
@Repository("sysPermissionDao")
public class SysPermissionDaoImpl extends CacheableDao<SysPermission, Long> implements SysPermissionDao {
	@Resource
	private SysPermissionMapper sysPermissionMapper;
	@Resource
	private Properties properties;


	private static final String CACHE_KEY_PERMISSION_BY_NO = "cache.%s.permission.by.no.%s";
	private static final String CACHE_KEY_PERMISSION_ALL = "cache.%s.permission.all.list";


	@Override
	protected BaseMapper<SysPermission, Long> getMapper() {
		return sysPermissionMapper;
	}

	@Override
	protected String getAppName() {
		return properties.getAppName();
	}

	@Override
	protected void onchange(SysPermission t) {
		deletePermissionByNoFromCache(t.getPermNo());
		deletePermissionAllFromCache();
	}

	@Override
	public int queryPermissionCount(List<Long> idList, Long parentId, String keywords, List<String> permTypeList
			, Boolean visible) {
		return sysPermissionMapper.queryPermissionCount(idList, parentId, keywords, permTypeList, visible);
	}

	@Override
	public List<SysPermission> queryPermissionList(List<Long> idList, Long parentId, String keywords, List<String> permTypeList
			, Boolean visible, Integer pageNo, Integer pageSize) {
		// idList / permTypeList 为空列表时，SQL 条件为 1 = 0，直接返回空结果
		if (idList != null && idList.isEmpty()) {
			return new ArrayList<>();
		}
		if (permTypeList != null && permTypeList.isEmpty()) {
			return new ArrayList<>();
		}

		List<SysPermission> allList = getPermissionAllFromCache();
		Set<Long> idSet = idList == null ? null : new HashSet<>(idList);
		Set<String> permTypeSet = permTypeList == null ? null : new HashSet<>(permTypeList);
		String kw = keywords == null ? "" : keywords.trim().toLowerCase();

		List<SysPermission> result = new ArrayList<>();
		for (SysPermission p: allList) {
			if (idSet != null && !idSet.contains(p.getId())) {
				continue;
			}
			if (parentId != null && !parentId.equals(p.getParentId())) {
				continue;
			}
			if (!kw.isEmpty()) {
				boolean match = (p.getPermNo() != null && p.getPermNo().toLowerCase().contains(kw))
						|| (p.getTitle() != null && p.getTitle().toLowerCase().contains(kw));
				if (!match) {
					continue;
				}
			}
			if (permTypeSet != null && !permTypeSet.contains(p.getPermType())) {
				continue;
			}
			if (visible != null && visible != p.isVisible()) {
				continue;
			}
			result.add(p);
		}
		// 与 SQL 的 order by order_num, id 保持一致
		result.sort(Comparator.comparingInt(SysPermission::getOrderNum).thenComparingLong(SysPermission::getId));

		if (pageNo != null && pageSize != null) {
			long from = Math.max(0L, (long) (pageNo - 1) * pageSize);
			if (pageSize <= 0 || from >= result.size()) {
				return new ArrayList<>();
			}
			int to = (int) Math.min(from + (long) pageSize, result.size());
			return new ArrayList<>(result.subList((int) from, to));
		}
		return result;
	}

	@Override
	public List<SysPermission> getPermissionAllFromCache() {
		String key = String.format(CACHE_KEY_PERMISSION_ALL, getAppName());
		List<SysPermission> list = cache.get(key);
		if (list != null) {
			return list;
		}
		list = sysPermissionMapper.findList(null, null, null);
		if (list == null) {
			list = new ArrayList<>();
		}
		cache.put(key, new ArrayList<>(list), DEFAULT_CACHE_TIMEOUT);
		return list;
	}

	@Override
	public void deletePermissionAllFromCache() {
		String key = String.format(CACHE_KEY_PERMISSION_ALL, getAppName());
		cache.delete(key);
	}

	@Override
	public SysPermission queryPermissionByNo(String permNo) {
		String key = String.format(CACHE_KEY_PERMISSION_BY_NO, getAppName(), permNo);
		SysPermission permission = cache.get(key);
		if (permission != null) {
			return permission;
		}

		permission = sysPermissionMapper.queryPermissionByNo(permNo);
		if (permission != null) {
			cache.put(key, permission, DEFAULT_CACHE_TIMEOUT);
		}
		return permission;
	}

	@Override
	public void deletePermissionByNoFromCache(String permNo) {
		String key = String.format(CACHE_KEY_PERMISSION_BY_NO, getAppName(), permNo);
		cache.delete(key);
	}

	@Override
	public int queryChildPermissionCount(long parentId) {
		return sysPermissionMapper.queryPermissionCount(null, parentId, null, null, null);
	}
}


