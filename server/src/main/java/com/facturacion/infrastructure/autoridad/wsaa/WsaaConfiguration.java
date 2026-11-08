package com.facturacion.infrastructure.autoridad.wsaa;

import com.facturacion.infrastructure.autoridad.wsaa.generated.LoginCms;
import com.facturacion.infrastructure.autoridad.wsaa.generated.LoginCmsResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpComponents5MessageSender;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WsaaProperties.class)
public class WsaaConfiguration {

    @Bean
    public Jaxb2Marshaller wsaaMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setClassesToBeBound(LoginCms.class, LoginCmsResponse.class);
        return marshaller;
    }

    @Bean
    public HttpComponents5MessageSender wsaaMessageSender(WsaaProperties properties) {
        HttpComponents5MessageSender sender = new HttpComponents5MessageSender();
        sender.setConnectionTimeout(properties.connectTimeout());
        sender.setReadTimeout(properties.readTimeout());
        return sender;
    }

    @Bean
    public WebServiceTemplate wsaaWebServiceTemplate(
            Jaxb2Marshaller wsaaMarshaller, HttpComponents5MessageSender wsaaMessageSender) {
        WebServiceTemplate template = new WebServiceTemplate(wsaaMarshaller);
        template.setMessageSender(wsaaMessageSender);
        return template;
    }
}
