package com.facturacion.infrastructure.autoridad.wsfe;

import com.facturacion.infrastructure.autoridad.wsfe.generated.ObjectFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.oxm.jaxb.Jaxb2Marshaller;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.http.HttpComponents5MessageSender;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WsfeProperties.class)
public class WsfeConfiguration {

    @Bean
    public Jaxb2Marshaller wsfeMarshaller() {
        Jaxb2Marshaller marshaller = new Jaxb2Marshaller();
        marshaller.setContextPath(ObjectFactory.class.getPackageName());
        return marshaller;
    }

    @Bean
    public HttpComponents5MessageSender wsfeMessageSender(WsfeProperties properties) {
        HttpComponents5MessageSender sender = new HttpComponents5MessageSender();
        sender.setConnectionTimeout(properties.connectTimeout());
        sender.setReadTimeout(properties.readTimeout());
        return sender;
    }

    @Bean
    public WebServiceTemplate wsfeWebServiceTemplate(
            Jaxb2Marshaller wsfeMarshaller, HttpComponents5MessageSender wsfeMessageSender) {
        WebServiceTemplate template = new WebServiceTemplate(wsfeMarshaller);
        template.setMessageSender(wsfeMessageSender);
        return template;
    }
}
