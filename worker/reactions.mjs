// This is a UI hint, not hardware authorization. The model cannot supply motor data.
const idle=()=>({v:1,gesture:"idle",preview_only:true});
const cues={
 en:[
  ["happy",/^(?:great news|congratulations|well done|that's wonderful|that is wonderful)(?=$|[!.,:\s])/u],
  ["sad",/^(?:i'm sorry to hear that|i am sorry to hear that|that sounds difficult)(?=$|[!.,:\s])/u],
  ["think",/^(?:let's think|let us think|let's work (?:it|this) out|let's figure (?:it|this) out)(?=$|[!.,:\s])/u]
 ],
 bn:[
  ["happy",/^(?:দারুণ খবর|অভিনন্দন|চমৎকার)(?=$|[!।,.\s])/u],
  ["sad",/^(?:শুনে খারাপ লাগল|শুনে দুঃখ পেলাম)(?=$|[!।,.\s])/u],
  ["think",/^(?:চলুন ভাবি|চলো ভাবি|ধাপে ধাপে দেখি)(?=$|[!।,.\s])/u]
 ]
};
export function previewReaction(answer,language){
  if(typeof answer!=="string"||!Object.hasOwn(cues,language))return idle();
  const opening=answer.slice(0,240).normalize("NFC").trimStart().toLowerCase().replaceAll("’","'");
  for(const [gesture,re] of cues[language])if(re.test(opening))return {v:1,gesture,preview_only:true};
  return idle();
}
