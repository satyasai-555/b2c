<#assign firstName = (user.firstName)!''>
<#assign lastName = (user.lastName)!''>
<#assign fullName = (firstName + ' ' + lastName)?trim>

WelHire verification code

Hello <#if fullName?has_content>${fullName}<#else>${(username!'Candidate')}</#if>

Use the following code to verify your identity and access your WelHire AI interview:

${code}

<#if ttl??>
<#assign expiryMinutes = (ttl / 60)?round>
This code is valid for ${expiryMinutes} minutes and can be used once.
</#if>

If you did not request this code, you can safely ignore this email.

This is an automated message from WelHire. Please do not reply.
