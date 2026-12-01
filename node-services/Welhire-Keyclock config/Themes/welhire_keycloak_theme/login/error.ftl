<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only">Unable to complete request</span>
    <#elseif section = "form">
        <@welhire.page
            title="We couldn’t complete that request"
            subtitle="The authentication request could not be processed."
            eyebrow="Something went wrong"
            visualTitle="Your account remains secure."
            visualText="Return to the application or restart sign in to try again.">
            <div class="flow-error-result" role="alert">
                <div class="flow-error-icon" aria-hidden="true">!</div>
                <p>${kcSanitize(message.summary)?no_esc}</p>
            </div>
            <#if realm.name == "welhire-candidate-app">
                <a class="login-button flow-button-link" id="restart-sign-in" href="/candidate/restart-login">
                    <span>Restart interview login</span>
                </a>
            <#else>
                <a class="login-button flow-button-link" id="restart-sign-in" href="/app/">
                    <span>Restart sign in</span>
                </a>
            </#if>
            <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
