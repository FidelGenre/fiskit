package com.invoicing.infrastructure.authority.registry;

import com.invoicing.infrastructure.authority.registry.generated.ObjectFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpComponents5MessageSender;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RegistryProperties.class)
public class RegistryConfiguration {

    @Bean
    public Jaxb2Marshaller registryMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(ObjectFactory.class.getPackageName());
        return marshaller;
    }

    @Bean
    public WebServiceTemplate registryWebServiceTemplate(Jaxb2Marshaller registryMarshaller,
            RegistryProperties properties) {
        HttpComponents5MessageSender sender = new HttpComponents5MessageSender();
        sender.setConnectionTimeout(properties.connectTimeout());
        sender.setReadTimeout(properties.readTimeout());
        WebServiceTemplate template = new WebServiceTemplate(registryMarshaller);
        template.setMessageSender(sender);
        return template;
    }
}
