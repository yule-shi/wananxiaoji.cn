const assert=require('node:assert/strict');
const fs=require('node:fs'),os=require('node:os'),path=require('node:path');
const esbuild=require('../web/node_modules/esbuild');
const directory=fs.mkdtempSync(path.join(os.tmpdir(),'wanan-proof-'));
try{
  const source=path.resolve(__dirname,'../web/src');
  esbuild.buildSync({entryPoints:[source+'/lib/sleep-app/psychology-loop.ts'],bundle:true,platform:'node',outfile:directory+'/proof.cjs',format:'cjs',alias:{'@':source}});
  const {computePersonalBodyFeelProof:proof}=require(directory+'/proof.cjs');
  const day=(actionCompleted,isEarlySleep,morningEnergy='fresh')=>({actionCompleted,isEarlySleep,morningEnergy});
  const few=proof([day(true,false),day(false,false)]);
  assert.equal(few.hasEnoughData,false);
  assert.match(few.summaryLine,/满 6 晚且两组各有至少 2 晚/);
  const oneGroup=proof(Array.from({length:6},()=>day(true,false)));
  assert.equal(oneGroup.hasEnoughData,false);assert.equal(oneGroup.baselineCount,0);
  const grouped=proof([day(true,false),day(false,true),day(true,true),...Array.from({length:3},()=>day(false,false,'groggy'))]);
  assert.equal(grouped.hasEnoughData,true);assert.equal(grouped.goodHabitCount,3);assert.equal(grouped.baselineCount,3);
  assert.equal(grouped.goodHabitFreshPct,100);assert.equal(grouped.baselineFreshPct,0);
  assert.match(grouped.summaryLine,/更常觉得清爽/);assert.doesNotMatch(grouped.summaryLine,/已经给出答案/);
  const lower=proof([...Array.from({length:3},()=>day(true,false,'groggy')),...Array.from({length:3},()=>day(false,false))]);
  assert.match(lower.summaryLine,/未必更清爽/);assert.doesNotMatch(lower.summaryLine,/差距不大/);
  const equal=proof([...Array.from({length:3},()=>day(true,false)),...Array.from({length:3},()=>day(false,false))]);
  assert.match(equal.summaryLine,/比例相近/);
  console.log('PASS personal body-feel comparison: six nights plus two per group, early sleep OR action completion, actual counts, higher/lower/equal wording without causal claims');
}finally{fs.rmSync(directory,{recursive:true,force:true});}
