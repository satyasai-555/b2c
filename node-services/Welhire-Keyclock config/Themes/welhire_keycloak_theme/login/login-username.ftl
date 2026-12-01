<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<#assign candidateLogin = realm.name == "welhire-candidate-app">
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only"><#if candidateLogin>Candidate sign in<#else>WelHire sign in</#if></span>
    <#elseif section = "form">
        <@welhire.page
            title=candidateLogin?then("Continue to your interview", "Continue to WelHire")
            subtitle=candidateLogin?then("Enter the email address associated with your candidate invitation.", "Enter your email or username to continue. You may be directed to your organization's sign-in page.")
            eyebrow=candidateLogin?then("WelHire Candidate", "WelHire sign in")
            visualTitle=candidateLogin?then("Your next opportunity is one step away.", "Secure access to your WelHire workspace.")
            visualText=candidateLogin?then("Sign in securely to access your interview and candidate workspace.", "Continue securely with your organization or another available sign-in method.")>
            <form class="login-form" action="${url.loginAction}" method="post">
                <#if messagesPerField.existsError('username')>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(messagesPerField.get('username'))?no_esc}</div>
                <#elseif message?has_content>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(message.summary)?no_esc}</div>
                </#if>
                <div class="input-group">
                    <label class="input-label" for="username"><#if candidateLogin>Email address<#elseif !realm.loginWithEmailAllowed>${msg("username")}<#elseif !realm.registrationEmailAsUsername>${msg("usernameOrEmail")}<#else>${msg("email")}</#if></label>
                    <div class="input-wrapper">
                        <span class="input-icon" aria-hidden="true">
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="5" width="18" height="14" rx="2"></rect><path d="m3 7 9 6 9-6"></path></svg>
                        </span>
                        <input type="<#if candidateLogin>email<#else>text</#if>" id="username" name="username" class="input-field"
                            placeholder="<#if candidateLogin>you@company.com<#else>Email or username</#if>" value="${(login.username!'')}" autocomplete="<#if candidateLogin>email<#else>username</#if>"
                            aria-invalid="<#if messagesPerField.existsError('username')>true<#else>false</#if>" autofocus required>
                    </div>
                </div>
                <#if realm.rememberMe && !usernameHidden??>
                    <label class="remember-row" for="rememberMe">
                        <input id="rememberMe" name="rememberMe" type="checkbox" <#if login.rememberMe??>checked</#if>>
                        <span>Remember this email</span>
                    </label>
                </#if>
                <button type="submit" class="login-button" name="login" id="kc-login"><span>Continue securely</span></button>
                <#if candidateLogin>
                    <p class="flow-help">Need help? <a href="mailto:support@welhire.ai?subject=WelHire%20Candidate%20Login%20Support">Contact support</a></p>
                    <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
                </#if>
            </form>
            <#if !candidateLogin && social?? && social.providers?has_content>
                <div class="provider-section" id="kc-social-providers">
                    <div class="provider-divider"><span>Or continue with</span></div>
                    <ul class="provider-list">
                        <#list social.providers as provider>
                            <li>
                                <a class="provider-link" href="${provider.loginUrl}" id="social-${provider.alias}">
                                    <span>${kcSanitize(provider.displayName!provider.alias)?no_esc}</span>
                                    <svg aria-hidden="true" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M5 12h14"></path><path d="m13 6 6 6-6 6"></path></svg>
                                </a>
                            </li>
                        </#list>
                    </ul>
                </div>
            </#if>
            <#if !candidateLogin>
                <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
            </#if>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
