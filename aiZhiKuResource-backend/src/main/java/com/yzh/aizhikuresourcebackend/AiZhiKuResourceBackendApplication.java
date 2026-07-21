package com.yzh.aizhikuresourcebackend;

import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@MapperScan("com.yzh.aizhikuresourcebackend.mapper")
/*开启AOP代理，exposeProxy = true 允许在被代理对象内部获取当前代理对象，比如说到数据库层面的事务问题就可以用得到*/
@EnableAsync
@EnableAspectJAutoProxy(exposeProxy = true)
@Slf4j
@SpringBootApplication
@EnableScheduling // 启动定时任务
public class AiZhiKuResourceBackendApplication {

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(AiZhiKuResourceBackendApplication.class);
        ConfigurableEnvironment env = application.run(args).getEnvironment();
        log.info("success start!");
        System.out.println("(♥◠‿◠)ﾉﾞ  启动成功   ლ(´ڡ`ლ)ﾞ");
        String port = env.getProperty("server.port");
        System.out.println("\n----------------------------------------------------------\n" +
                " Application TJ-Manage is running! Access URLs:\n" +
                " Local:        http://localhost:" + port + "/\n" +
                " External:     http://localhost" +  ":" + port + "/\n" +
                " Swagger文档:  http://localhost" + ":" + port + "/swagger-ui/index.html\n" +
                " Knife4j文档:  http://localhost" +  ":" + port + "/api/doc.html" + "\n" +
                "----------------------------------------------------------");

    }

}
