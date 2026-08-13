package com.xy.lucky.job.core;

import com.xy.lucky.job.annotation.LuckyJob;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 任务注册中心
 * 负责扫描 @LuckyJob 注解的方法并注册到本地容器
 *
 * @author lucky
 */
@Slf4j
public class JobRegistry implements ApplicationContextAware, SmartInitializingSingleton, DisposableBean {

    /**
     * 任务处理器缓存
     * key: jobName
     * value: JobHandler
     */
    private final Map<String, JobHandler> jobHandlerMap = new ConcurrentHashMap<>();
    private ApplicationContext applicationContext;

    public JobHandler getJobHandler(String jobName) {
        return jobHandlerMap.get(jobName);
    }

    public Map<String, JobHandler> getJobHandlerMap() {
        return Map.copyOf(jobHandlerMap);
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    @Override
    public void afterSingletonsInstantiated() {
        initJobHandler();
    }

    private void initJobHandler() {
        String[] beanNames = applicationContext.getBeanNamesForType(Object.class, false, false);
        for (String beanName : beanNames) {
            Object bean = applicationContext.getBean(beanName);
            Method[] methods = ReflectionUtils.getAllDeclaredMethods(bean.getClass());
            for (Method method : methods) {
                LuckyJob luckyJob = AnnotationUtils.findAnnotation(method, LuckyJob.class);
                if (luckyJob != null) {
                    String jobName = luckyJob.value();
                    if (jobName == null || jobName.isBlank()) {
                        jobName = method.getName();
                    }

                    // 允许访问私有方法
                    ReflectionUtils.makeAccessible(method);
                    JobHandler handler = new JobHandler(bean, method, luckyJob);
                    JobHandler previous = jobHandlerMap.putIfAbsent(jobName, handler);
                    if (previous != null) {
                        throw new IllegalStateException("lucky-job jobName[" + jobName + "] conflict");
                    }
                    log.info(">>>>>> lucky-job register jobName success: {}", jobName);
                }
            }
        }
    }

    @Override
    public void destroy() throws Exception {
        jobHandlerMap.clear();
    }

    /**
     * 内部类：任务处理器封装
     */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class JobHandler {
        private Object target;
        private Method method;
        private LuckyJob annotation;

        public Object execute(Object... args) throws Exception {
            return method.invoke(target, args);
        }
    }
}
