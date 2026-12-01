<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only">Action complete</span>
    <#elseif section = "form">
        <@welhire.page
            title="Action completed"
            subtitle="Your request has been processed successfully."
            image="password-success.jpg"
            eyebrow="All done"
            visualTitle="You’re ready to continue."
            visualText="Your account changes have been saved securely.">
            <div class="flow-result" role="status">
                <div class="flow-result-icon" aria-hidden="true">
                    <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="m5 12 4 4L19 6"></path></svg>
                </div>
                <#if message?has_content>
                    <p>${kcSanitize(message.summary)?no_esc}</p>
                <#else>
                    <p>You can now continue to sign in with your credentials.</p>
                </#if>
            </div>
            <#if pageRedirectUri??>
                <a class="login-button flow-button-link" href="${pageRedirectUri}"><span>Continue</span></a>
            <#elseif actionUri??>
                <a class="login-button flow-button-link" href="${actionUri}"><span>Continue</span></a>
            <#elseif client?? && client.baseUrl?has_content>
                <a class="login-button flow-button-link" href="${client.baseUrl}"><span>Continue</span></a>
            <#else>
                <a class="login-button flow-button-link" href="${url.loginUrl}"><span>Back to sign in</span></a>
            </#if>
            <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
