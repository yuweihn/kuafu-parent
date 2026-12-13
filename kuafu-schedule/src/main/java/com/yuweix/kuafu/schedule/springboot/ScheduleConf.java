package com.yuweix.kuafu.schedule.springboot;


import com.yuweix.kuafu.data.elect.Elector;
import com.yuweix.kuafu.schedule.ScheduleAspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

import java.util.Collections;
import java.util.Map;


/**
 * @author yuwei
 */
public class ScheduleConf {
	private static final Logger log = LoggerFactory.getLogger(ScheduleConf.class);

	@ConditionalOnMissingBean(ScheduleAspect.class)
	@Bean
	public ScheduleAspect scheduleAspect(ObjectProvider<Elector> electors
			, @Autowired(required = false) Map<String, Elector> electorBeans
			, @Value("${kuafu.schedule.elector:#{null}}") String electorName) {
		ScheduleAspect scheduleAspect = new ScheduleAspect();
		scheduleAspect.setElector(resolveElector(electors, electorBeans, electorName));
		return scheduleAspect;
	}

	/**
	 * 容器中存在多个Elector时，取 kuafu.schedule.elector 指定的bean名称对应的那个；
	 * 未指定时按类型取（唯一或标@Primary才返回）；
	 * 无法确定Elector时不抛异常，仅记录告警并返回null（由AbstractTask退化为本地选主兜底）。
	 */
	private static Elector resolveElector(ObjectProvider<Elector> electors
			, Map<String, Elector> electorBeans, String electorName) {
		Map<String, Elector> beans = electorBeans == null ? Collections.emptyMap() : electorBeans;

		//显式指定了bean名称：按名取，取不到告警（多节点下退化为本地选主可能导致任务重复执行）
		if (electorName != null && !electorName.trim().isEmpty()) {
			String name = electorName.trim();
			Elector elector = beans.get(name);
			if (elector == null) {
				log.error("Elector bean '{}' not found. available elector beans: {}. "
						+ "Tasks will fall back to local election.", name, beans.keySet());
			}
			return elector;
		}

		//未指定：按bean数量精确分支。这两种属于正常兜底，用warn，避免污染错误日志
		if (beans.isEmpty()) {
			log.warn("No Elector bean found. Provide an Elector bean (e.g. RedisElector) "
					+ "or set 'kuafu.schedule.elector'; otherwise tasks fall back to local election. "
					+ "If scheduling is not needed, set 'kuafu.boot.schedule.enabled=false'.");
			return null;
		}
		Elector elector = electors.getIfUnique();
		if (elector == null) {
			//多个Elector且无@Primary，无法判定，告警并交给本地选主兜底
			log.warn("Multiple Elector beans exist and none is @Primary, "
					+ "set 'kuafu.schedule.elector' to specify one. available: {}. "
					+ "Tasks will fall back to local election.", beans.keySet());
		}
		return elector;
	}
}
