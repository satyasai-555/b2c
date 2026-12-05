import test from 'node:test';
import assert from 'node:assert/strict';
import { SourceTextModule, createContext } from 'node:vm';
import { readFileSync } from 'node:fs';
import { resolve, dirname } from 'node:path';

// Actual compiled CV API and CSRF transport. Only the environment and network are simulated.
async function client(fetch) {
    const context = createContext({ fetch, Headers, File });
    const modules = new Map();
    function load(path) {
        if (!modules.has(path)) modules.set(path, new SourceTextModule(readFileSync(path,'utf8'), {
            context, identifier:path, initializeImportMeta(meta) { meta.env = {VITE_JAVA_API_BASE_URL:'https://java.example.invalid'}; }
        }));
        return modules.get(path);
    }
    const main = load(resolve(process.env.CV_IDS_COMPILED,'services/cvApi.js'));
    await main.link((specifier, parent) => load(resolve(dirname(parent.identifier),specifier+'.js')));
    await main.evaluate();
    return main.namespace.cvApi;
}
const cvId='695d127a80a05836ac88cb6b';
const wrong='695d127a80a05836ac88cb6c';
const legacy='12345678-1234-4321-8765-123456789abc';
const file=new File(['test'],'cv.pdf',{type:'application/pdf'});
const goals={targetRole:'Engineer',minExperience:1,maxExperience:3,preferredLocation:'Hyderabad'};
const methods=[['completeUpload',[cvId],'/complete','POST'],['saveGoals',[cvId,goals],'/goals','PUT'],['analyze',[cvId],'/analysis','POST'],['getPreview',[cvId],'/analysis/preview','GET']];
function mockResponse(id) {
    const calls=[];
    const fetch=async(url,init)=>{
        calls.push({url,init});
        return Response.json(url.endsWith('/api/v1/csrf')?{headerName:'X-CSRF-TOKEN',token:'test-csrf'}:{cvId:id});
    };
    return {calls,fetch};
}
const badResponse=e=>e.code==='INVALID_SERVER_RESPONSE';
test('upload initialization returns canonical business CV ID, preserving cookie and CSRF transport',async()=>{
    const mock=mockResponse(cvId);const api=await client(mock.fetch);
    assert.equal((await api.initializeUpload(file)).cvId,cvId);
    assert.equal(mock.calls.length,2);
    const {url,init}=mock.calls[1];
    assert.equal(url,'https://java.example.invalid/api/v1/cv-uploads');
    assert.equal(init.credentials,'include');assert.equal(init.headers.get('X-CSRF-TOKEN'),'test-csrf');
    assert.equal(init.headers.get('Authorization'),null);
});
for(const invalid of [legacy,cvId.toUpperCase(),cvId+'\n',undefined])test(`initialization rejects invalid CV ID ${JSON.stringify(invalid)}`,async()=>{
    const mock=mockResponse(invalid);const api=await client(mock.fetch);await assert.rejects(api.initializeUpload(file),badResponse);
});
for(const [name,args,suffix,method] of methods){
    test(`${name} uses canonical CV ID and existing request security`,async()=>{
        const mock=mockResponse(cvId);const api=await client(mock.fetch);
        assert.equal((await api[name](...args)).cvId,cvId);
        assert.equal(mock.calls.length,method==='GET'?1:2);
        const {url,init}=mock.calls.at(-1);
        assert.equal(url,`https://java.example.invalid/api/v1/cv-uploads/${cvId}${suffix}`);
        assert.equal(init.method,method);assert.equal(init.credentials,'include');
        assert.equal(init.headers.get('X-CSRF-TOKEN'),method==='GET'?null:'test-csrf');
    });
    test(`${name} rejects legacy CV UUID before HTTP`,async()=>{
        const api=await client(async()=>assert.fail('unexpected request'));
        assert.throws(()=>api[name](legacy,...args.slice(1)),e=>e.code==='INVALID_REQUEST');
    });
    test(`${name} rejects mismatched CV response`,async()=>{
        const mock=mockResponse(wrong);const api=await client(mock.fetch);await assert.rejects(api[name](...args),badResponse);
    });
}
