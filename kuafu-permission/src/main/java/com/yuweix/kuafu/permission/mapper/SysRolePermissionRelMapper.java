package com.yuweix.kuafu.permission.mapper;


import com.yuweix.kuafu.dao.PersistUtil;
import com.yuweix.kuafu.dao.mybatis.BaseMapper;
import com.yuweix.kuafu.dao.mybatis.provider.AbstractProvider;
import com.yuweix.kuafu.permission.model.SysRolePermissionRel;
import org.apache.ibatis.annotations.DeleteProvider;
import org.apache.ibatis.annotations.InsertProvider;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;

import java.util.List;
import java.util.Map;


/**
 * @author yuwei
 */
public interface SysRolePermissionRelMapper extends BaseMapper<SysRolePermissionRel, Long> {
	@SelectProvider(type = Provider.class, method = "queryByRoleIdAndPermId")
	SysRolePermissionRel queryByRoleIdAndPermId(@Param("roleId")long roleId, @Param("permId")long permId);

	@SelectProvider(type = Provider.class, method = "queryListByRoleId")
	List<SysRolePermissionRel> queryListByRoleId(@Param("roleId")long roleId);

	@SelectProvider(type = Provider.class, method = "queryPermIdListByRoleId")
	List<Long> queryPermIdListByRoleId(@Param("roleId")long roleId);

	@DeleteProvider(type = Provider.class, method = "batchDeleteByIds")
	int batchDeleteByIds(@Param("roleId")long roleId, @Param("ids")List<Long> ids);

	@InsertProvider(type = Provider.class, method = "batchInsert")
	int batchInsert(@Param("list")List<SysRolePermissionRel> list);
	
	class Provider extends AbstractProvider {
		public String queryByRoleIdAndPermId(Map<String, Object> param) {
			StringBuilder builder = new StringBuilder("");
			builder.append("  select ").append(PersistUtil.getAllColumnSql(SysRolePermissionRel.class))
					.append(" from ").append(PersistUtil.getTableName(SysRolePermissionRel.class))
					.append(" where role_id = #{roleId} and perm_id = #{permId} ");
			return builder.toString();
		}

		public String queryListByRoleId(Map<String, Object> param) {
			StringBuilder builder = new StringBuilder("");
			builder.append("  select ").append(PersistUtil.getAllColumnSql(SysRolePermissionRel.class))
					.append(" from ").append(PersistUtil.getTableName(SysRolePermissionRel.class))
					.append(" where role_id = #{roleId} ");
			return builder.toString();
		}

		public String queryPermIdListByRoleId(Map<String, Object> param) {
			StringBuilder builder = new StringBuilder("");
			builder.append("  select perm_id ")
					.append(" from ").append(PersistUtil.getTableName(SysRolePermissionRel.class))
					.append(" where role_id = #{roleId} ");
			return builder.toString();
		}

		public String batchDeleteByIds(Map<String, Object> param) {
			StringBuilder builder = new StringBuilder("");
			builder.append("<script>");
			builder.append(" delete from ").append(PersistUtil.getTableName(SysRolePermissionRel.class))
					.append(" where role_id = #{roleId} and id in ");
			builder.append("<foreach item='item' collection='ids' open='(' separator=',' close=')'>#{item}</foreach>");
			builder.append("</script>");
			return builder.toString();
		}

		public String batchInsert(Map<String, Object> param) {
			StringBuilder builder = new StringBuilder("");
			builder.append("<script>");
			builder.append(" insert into ").append(PersistUtil.getTableName(SysRolePermissionRel.class))
					.append(" (id, role_id, perm_id, version, creator, create_time) values ");
			builder.append("<foreach item='item' collection='list' open='' separator=',' close=''>")
					.append("(#{item.id}, #{item.roleId}, #{item.permId}, #{item.version}, #{item.creator}, #{item.createTime})")
					.append("</foreach>");
			builder.append("</script>");
			return builder.toString();
		}
	}
}
