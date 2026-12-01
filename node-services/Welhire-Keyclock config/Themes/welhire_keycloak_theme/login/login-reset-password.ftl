<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only">Reset password</span>
    <#elseif section = "form">
        <@welhire.page
            title="Forgot your password?"
            subtitle="Enter your registered email and we’ll send you secure reset instructions."
            eyebrow="Account recovery"
            visualTitle="Let’s get you back into your account."
            visualText="We’ll verify your identity before allowing any password change.">
            <form action="${url.loginAction}" method="post" class="login-form">
                <#if messagesPerField.existsError('username')>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(messagesPerField.get('username'))?no_esc}</div>
                <#elseif message?has_content>
                    <div class="error-msg" role="alert" aria-live="polite">${kcSanitize(message.summary)?no_esc}</div>
                </#if>
                <div class="input-group">
                    <label class="input-label" for="username">Email address</label>
                    <div class="input-wrapper">
                        <span class="input-icon" aria-hidden="true">
                            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="5" width="18" height="14" rx="2"></rect><path d="m3 7 9 6 9-6"></path></svg>
                        </span>
                        <input type="email" class="input-field" id="username" name="username"
                            placeholder="you@company.com" autocomplete="email" autofocus
                            value="${(auth.attemptedUsername!'')}"
                            aria-invalid="<#if messagesPerField.existsError('username')>true<#else>false</#if>" required>
                    </div>
                    <p class="helper-text">Check your inbox and spam folder after submitting.</p>
                </div>
                <button type="submit" class="login-button"><span>Send reset link</span></button>
                <a href="${url.loginUrl}" class="flow-back-link">Back to sign in</a>
                <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
            </form>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
