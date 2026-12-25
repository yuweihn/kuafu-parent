package com.yuweix.kuafu.permission.dao;


import com.yuweix.kuafu.dao.mybatis.Dao;
import com.yuweix.kuafu.permission.model.SysRolePermissionRel;

import java.util.List;


/**
 * @author yuwei
 */
public interface SysRolePermissionRelDao extends Dao<SysRolePermissionRel, Long> {
	List<SysRolePermissionRel> queryListByRoleId(long roleId);

	List<Long> queryPermIdListByRoleId(long roleId);

	/**
	 * 数据来源于下面几个表，当这几个表的数据有变化，则清掉缓存中的当前数据
	 * SysRolePermissionRel
	 */
	SysRolePermissionRel queryByRoleIdAndPermId(long roleId, long permId);
	void deleteByRoleIdAndPermIdFromCache(long roleId, long permId);

	/**
	 * 增量批量保存：一次批量删除、一次批量插入，并合并清理相关缓存
	 * 这里的roleId是同一个
	 */
	void batchSave(List<SysRolePermissionRel> deleteList, List<SysRolePermissionRel> insertList);
}
