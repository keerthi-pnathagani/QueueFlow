
package com.queueflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class QueueflowBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(QueueflowBackendApplication.class, args);
    }
}
