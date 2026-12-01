<#import "template.ftl" as layout>
<#import "welhire-layout.ftl" as welhire>
<@layout.registrationLayout displayInfo=false displayMessage=false; section>
    <#if section = "header">
        <span class="sr-only">Sign out confirmation</span>
    <#elseif section = "form">
        <@welhire.page
            title="Sign out of WelHire?"
            subtitle="Confirm that you want to end your current secure session."
            eyebrow="Session security"
            visualTitle="Your work stays protected when you sign out."
            visualText="You can sign back in whenever you’re ready to continue.">
            <div class="flow-notice">
                <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="9"></circle><path d="M12 8v4M12 16h.01"></path></svg>
                <p>You’ll need to enter your credentials again to access your account.</p>
            </div>
            <form action="${url.logoutConfirmAction}" method="post" class="login-form">
                <input type="hidden" name="session_code" value="${logoutConfirm.code}">
                <div class="flow-button-row">
                    <#if !logoutConfirm.skipLink && client?? && client.baseUrl?has_content>
                        <a class="flow-outline-button flow-outline-link" href="${client.baseUrl}">${msg("doCancel")}</a>
                    </#if>
                    <button type="submit" class="login-button" name="confirmLogout"><span>${msg("doLogout")}</span></button>
                </div>
            </form>
            <div class="watermark"><span class="status-dot" aria-hidden="true"></span>Protected by WelHire IAM</div>
        </@welhire.page>
    </#if>
</@layout.registrationLayout>
