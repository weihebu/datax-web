package com.wugui.datax.admin.core.thread;

import com.wugui.datatx.core.enums.RegistryConfig;
import com.wugui.datax.admin.core.conf.JobAdminConfig;
import com.wugui.datax.admin.entity.JobGroup;
import com.wugui.datax.admin.entity.JobRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * job registry instance
 * @author xuxueli 2016-10-02 19:10:24
 */
public class JobRegistryMonitorHelper {
	private static Logger logger = LoggerFactory.getLogger(JobRegistryMonitorHelper.class);

	private static JobRegistryMonitorHelper instance = new JobRegistryMonitorHelper();
	public static JobRegistryMonitorHelper getInstance(){
		return instance;
	}

	private Thread registryThread;
	private volatile boolean toStop = false;
	public void start(){
		toStop = false;
		registryThread = new Thread(() -> {
			while (!toStop) {
				try {
					refreshRegistryOnce();
				} catch (Exception e) {
					if (!toStop) {
						logger.error(">>>>>>>>>>> datax-web, job registry monitor thread error", e);
					}
				}
				try {
					TimeUnit.SECONDS.sleep(RegistryConfig.BEAT_TIMEOUT);
				} catch (InterruptedException e) {
					if (!toStop) {
						logger.error(">>>>>>>>>>> datax-web, job registry monitor thread error", e);
					}
				}
			}
			logger.info(">>>>>>>>>>> datax-web, job registry monitor thread stop");
		});
		registryThread.setDaemon(true);
		registryThread.setName("datax-web, admin JobRegistryMonitorHelper");
		registryThread.start();
	}

	/**
	 * Execute one registry refresh and dead-executor offline alarm cycle.
	 */
	public void refreshRegistryOnce() {
		JobAdminConfig adminConfig = JobAdminConfig.getAdminConfig();
		if (adminConfig == null) {
			return;
		}
		// auto registry group
		List<JobGroup> groupList = adminConfig.getJobGroupMapper().findByAddressType(0);
		if (groupList == null || groupList.isEmpty()) {
			return;
		}

		// remove dead address (admin/executor) atomically so multi-admin clusters do not duplicate offline alarms
		Date now = new Date();
		List<JobRegistry> deadList = adminConfig.getJobRegistryMapper().findDeadRegistries(RegistryConfig.DEAD_TIMEOUT, now);
		List<JobRegistry> removedDeadExecutors = new ArrayList<>();
		if (deadList != null && !deadList.isEmpty()) {
			for (JobRegistry dead : deadList) {
				if (dead.getId() == null) {
					continue;
				}
				int removed = adminConfig.getJobRegistryMapper().removeDead(Collections.singletonList(dead.getId()));
				if (removed > 0 && RegistryConfig.RegistType.EXECUTOR.name().equals(dead.getRegistryGroup())) {
					removedDeadExecutors.add(dead);
				}
			}
		}

		// fresh online address (admin/executor)
		HashMap<String, List<String>> appAddressMap = new HashMap<>();
		List<JobRegistry> list = adminConfig.getJobRegistryMapper().findAll(RegistryConfig.DEAD_TIMEOUT, now);
		if (list != null) {
			for (JobRegistry item : list) {
				if (RegistryConfig.RegistType.EXECUTOR.name().equals(item.getRegistryGroup())) {
					String appName = item.getRegistryKey();
					List<String> registryList = appAddressMap.computeIfAbsent(appName, k -> new ArrayList<>());
					if (!registryList.contains(item.getRegistryValue())) {
						registryList.add(item.getRegistryValue());
					}
				}
			}
		}

		// fresh group address
		Map<String, JobGroup> appGroupMap = new HashMap<>();
		for (JobGroup group : groupList) {
			appGroupMap.put(group.getAppName(), group);
			List<String> registryList = appAddressMap.get(group.getAppName());
			String addressListStr = null;
			if (registryList != null && !registryList.isEmpty()) {
				Collections.sort(registryList);
				addressListStr = String.join(",", registryList);
			}
			group.setAddressList(addressListStr);
			adminConfig.getJobGroupMapper().update(group);
		}

		// notify executor offline alarms after group addresses are updated
		for (JobRegistry deadExecutor : removedDeadExecutors) {
			JobGroup group = appGroupMap.get(deadExecutor.getRegistryKey());
			List<String> remaining = appAddressMap.getOrDefault(deadExecutor.getRegistryKey(), Collections.emptyList());
			adminConfig.getJobAlarmer().alarmExecutorOffline(group, deadExecutor, remaining);
		}
	}

	public void toStop(){
		toStop = true;
		if (registryThread == null) {
			return;
		}
		// interrupt and wait
		registryThread.interrupt();
		try {
			registryThread.join();
		} catch (InterruptedException e) {
			logger.error(e.getMessage(), e);
		}
	}

}
